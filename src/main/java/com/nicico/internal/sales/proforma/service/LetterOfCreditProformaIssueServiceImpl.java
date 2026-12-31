package com.nicico.internal.sales.proforma.service;

import com.nicico.internal.sales.customer.model.CustomerModel;
import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.goods.model.GoodsBucketModel;
import com.nicico.internal.sales.goods.model.GoodsModel;
import com.nicico.internal.sales.goods.special.service.OfferTextProcess;
import com.nicico.internal.sales.ime.trade.IMETradeModel;
import com.nicico.internal.sales.proforma.dto.*;
import com.nicico.internal.sales.proforma.enums.*;
import com.nicico.internal.sales.proforma.model.ProformaDetailModel;
import com.nicico.internal.sales.proforma.model.ProformaGoodItemModel;
import com.nicico.internal.sales.proforma.model.ProformaMasterModel;
import com.nicico.internal.sales.proforma.repository.ProformaDetailRepository;
import com.nicico.internal.sales.proforma.repository.ProformaGoodItemRepository;
import com.nicico.internal.sales.proforma.repository.ProformaMasterRepository;
import com.nicico.internal.sales.reversal.dto.ProformaReversalCreateRequest;
import com.nicico.internal.sales.salecondition.model.SaleConditionModel;
import com.nicico.internal.sales.util.date.DateUtility;
import com.nicico.internal.sales.wf.dto.ProformaVariablesInput;
import com.nicico.internal.sales.wf.service.ProcessVariableProvider;
import com.nicico.internal.sales.wf.service.ProformaProcessService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import static com.nicico.internal.sales.proforma.service.ProformaModelHelper.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class LetterOfCreditProformaIssueServiceImpl implements LetterOfCreditProformaIssueService {

	private static final String ERR_PROFORMA_ACCESS_DENIED = "شما اجازه شروع فرایند صدور پیش فاکتور را ندارید";
	private static final String ERR_ISSUE_TYPE_INVALID = "نوع پیش فاکتور باید گشایش اعتبار اسنادی باشد";
	private static final String ERR_WEIGHT_NOT_DEFINED = "وزن پیش فاکتور تعریف نشده است";
	private static final String ERR_TRADE_ID_REQUIRED = "شناسه آگهی عرضه الزامی است";
	private static final String DEFAULT_PLACEHOLDER = "-";
	private static final String SETTLEMENT_TYPE_DEFAULT = SettlementType.UNKNOWN.name();
	private static final BigDecimal EXTRA_BILL_PERCENT_DEFAULT = BigDecimal.ZERO;

	private final ProformaMasterRepository proformaMasterRepository;
	private final ProformaDetailRepository proformaDetailRepository;
	private final ProformaGoodItemRepository proformaGoodItemRepository;
	private final ProformaProcessService proformaProcessService;
	private final ProformaValidationService proformaValidationService;
	private final ProformaContractService proformaContractService;
	private final ProformaSerialService proformaSerialService;
	private final PreciousMetalProformaSupport preciousMetalProformaSupport;
	private final OfferTextProcess offerTextProcess;
	private final ProcessVariableProvider processVariableProvider;

	// ==================== PUBLIC SERVICE METHODS ====================

	@Override
	@Transactional(rollbackFor = Exception.class)
	public String create(PerfomaCreateRequest requestDto) {
		log.debug("Creating letter of credit opening proforma for tradeId: {}", requestDto.getTradeId());

		checkAccessAndIssueType(requestDto);

		proformaValidationService.validateProformaData(requestDto);
		proformaValidationService.validateDate(requestDto);

		ProformaMasterModel model = createProformaMaster(requestDto);

		startWorkflowProcess(model);
		proformaMasterRepository.saveAndFlush(model);

		log.info("Letter of credit opening proforma created successfully with contractNo: {}", model.getContractNo());
		return model.getContractNo().toString();
	}

	@Override
	@Transactional(rollbackFor = Exception.class)
	public ProformaMasterModel createProformaMaster(PerfomaCreateRequest requestDto) {
		log.debug("Creating letter of credit opening proforma master for tradeId: {}", requestDto.getTradeId());

		ProformaModelResponse contractDetail = getContractDetail(requestDto);
		ProformaMasterModel masterModel = contractDetail.getMasterModel();

		List<ProformaDetailModel> detailModels = distinctDetails(contractDetail.getDetailModels());
		syncMasterGoodNameFromDetails(masterModel, detailModels);

		ProformaMasterModel savedMaster = proformaMasterRepository.saveAndFlush(masterModel);
		saveDetailAndGoodItems(detailModels, savedMaster.getId());
		savedMaster.setProformaDetailModelLists(detailModels);
		proformaMasterRepository.flush();

		log.info("Letter of credit opening proforma master created successfully with id: {}", savedMaster.getId());
		return savedMaster;
	}

	// ==================== PURE DETAIL GENERATION ====================

	@Override
	@Transactional(readOnly = true)
	public List<ProformaDetailModel> generatePureDetail(ProformaReversalCreateRequest requestDto) {
		log.debug("Generating pure letter of credit detail for tradeId: {}", requestDto.getTradeId());

		int jalaliYear = resolveJalaliYear(requestDto);
		ProformaCreationContext context = proformaContractService.getProformaCreationData(
				requestDto.getTradeId(), null, jalaliYear);
		SaleConditionModel saleConditionModel = context.getSaleConditionModel();

		ProformaIssueType issueType = resolveIssueType(requestDto);

		PerformaDetailGenerator params = new PerformaDetailGenerator(
				toPureDetailRequest(requestDto, context.getTradeModel(), saleConditionModel, issueType),
				context.getTradeModel(),
				proformaContractService.getVat(jalaliYear),
				context.getGoodsModel(),
				jalaliYear,
				context.getGoodsBucketModel(),
				saleConditionModel);

		ProformaGoodItemModel goodItem = usePreciousMetalCalculation(requestDto.getNetWeight())
				? generatePreciousGoodItem(params)
				: generateProformaGoodItem(params, 0);
		DetailTotals detailTotals = calculateDetailTotals(List.of(goodItem));

		ProformaDetailModel detailModel = buildDetailModel(
				params,
				proformaSerialService.getProformaSerial(1).get(0),
				detailTotals,
				List.of(goodItem));
		detailModel.setProformaIssueType(issueType);

		goodItem.setProformaDetailModel(detailModel);

		return List.of(detailModel);
	}

	/**
	 * تولید آیتم کالای فلزات گرانبها با استفاده از محاسبه مشترک
	 * {@link PreciousMetalProformaSupport} بر اساس وزن خالص درخواست.
	 */
	private ProformaGoodItemModel generatePreciousGoodItem(PerformaDetailGenerator params) {
		PreciousMetalDetailGenerator preciousParams = new PreciousMetalDetailGenerator(
				toPreciousRequest(params.requestDto()),
				params.tradeModel(),
				params.vat(),
				params.good(),
				params.jalaliYear(),
				proformaContractService.getCustomerModel(params.tradeModel().getBuyerNationalCode()),
				params.goodsBucketModel(),
				params.saleConditionModel());
		return preciousMetalProformaSupport.generateProformaGoodItem(preciousParams);
	}

	private PreciousMetalProfomaCreateRequest toPreciousRequest(PerfomaCreateRequest requestDto) {
		PreciousMetalProfomaCreateRequest request = new PreciousMetalProfomaCreateRequest();
		request.setContractNo(requestDto.getContractNo());
		request.setTradeId(requestDto.getTradeId());
		request.setTotalWeight(requestDto.getTotalWeight());
		request.setNetWeight(requestDto.getParts() != null && !requestDto.getParts().isEmpty()
				? requestDto.getParts().get(0)
				: requestDto.getTotalWeight());
		request.setOrderDate(requestDto.getOrderDate());
		request.setDeadlineDays(requestDto.getDeadlineDays());
		request.setProformaIssueType(requestDto.getProformaIssueType());
		return request;
	}

	/**
	 * نوع پیش فاکتور: از درخواست؛ در غیر این صورت نوع گشایش اعتبار اسنادی.
	 */
	private ProformaIssueType resolveIssueType(ProformaReversalCreateRequest requestDto) {
		return requestDto.getProformaIssueType() != null
				? requestDto.getProformaIssueType()
				: ProformaIssueType.LETTER_OF_CREDIT_OPENING;
	}

	/**
	 * تبدیل درخواست به درخواست صدور پیش فاکتور معادل؛ یک ردیف با وزن خالص درخواست.
	 */
	private PerfomaCreateRequest toPureDetailRequest(
			ProformaReversalCreateRequest requestDto,
			IMETradeModel tradeModel,
			SaleConditionModel saleConditionModel,
			ProformaIssueType issueType) {
		BigDecimal weight = resolveWeight(requestDto, tradeModel);
		PerfomaCreateRequest request = new PerfomaCreateRequest();
		request.setContractNo(requestDto.getContractNo());
		request.setTradeId(requestDto.getTradeId());
		request.setTotalWeight(weight);
		request.setParts(List.of(weight));
		request.setProformaIssueType(issueType);
		request.setOrderDate(requestDto.getOrderDate());
		request.setDeadlineDays(saleConditionModel.getShippingDeadline());
		return request;
	}

	/**
	 * وزن/مقدار فروش: وزن خالص درخواست، در غیر این صورت مقدار قرارداد.
	 */
	private BigDecimal resolveWeight(ProformaReversalCreateRequest requestDto, IMETradeModel tradeModel) {
		if (requestDto.getNetWeight() != null) {
			return requestDto.getNetWeight();
		}
		if (requestDto.getParts() != null && !requestDto.getParts().isEmpty()
				&& requestDto.getTotalWeight() != null) {
			return requestDto.getTotalWeight();
		}
		if (tradeModel != null && tradeModel.getUnitCount() != null) {
			return BigDecimal.valueOf(tradeModel.getUnitCount());
		}
		return BigDecimal.ZERO;
	}

	/**
	 * سال مالی: بر اساس تاریخ سفارش درخواست و در صورت نبود آن بر اساس سال تاریخ قرارداد.
	 */
	private int resolveJalaliYear(ProformaReversalCreateRequest  requestDto) {
		if (requestDto.getOrderDate() != null) {
			return DateUtility.getJalaliYear(requestDto.getOrderDate());
		}
		String contractDate = proformaContractService.getTradeModel(requestDto.getTradeId()).getContractDate();
		if (contractDate != null && contractDate.length() >= 4) {
			return Integer.parseInt(contractDate.substring(0, 4));
		}
		return DateUtility.getJalaliYear(null);
	}

	// ==================== CONTRACT DETAIL ====================

	@Override
	@Transactional(readOnly = true)
	public ProformaModelResponse getContractDetail(PerfomaCreateRequest requestDto) {
		log.debug("Building letter of credit opening contract detail for tradeId: {}", requestDto.getTradeId());

		if (requestDto.getTradeId() == null) {
			throw new InternalSaleCustomException.ValidationException(ERR_TRADE_ID_REQUIRED);
		}

		int jalaliYear = DateUtility.getJalaliYear(requestDto.getOrderDate());
		ProformaCreationContext context = proformaContractService.getProformaCreationData(
				requestDto.getTradeId(), null, jalaliYear);

		PerformaDetailGenerator params = createDetailGenerator(requestDto, context, jalaliYear);
		List<ProformaDetailModel> detailModels = generatePerformaDetailList(params);

		Totals totals = calculateTotals(detailModels);
		CashCreditPercentages percentages = calculateCashCreditPercentages(context.getGoodsBucketModel(), false);

		ProformaMasterModel masterModel = buildMasterModel(
				context.getTradeModel(), context.getGoodsModel(), context.getCustomerModel(),
				context.getGoodsBucketModel(), requestDto, totals, percentages);

		setupFullRelationships(masterModel, detailModels);

		return ProformaModelResponse.builder()
				.masterModel(masterModel)
				.detailModels(detailModels)
				.build();
	}

	private PerformaDetailGenerator createDetailGenerator(
			PerfomaCreateRequest requestDto,
			ProformaCreationContext context,
			int jalaliYear) {

		PerfomaCreateRequest detailRequest = new PerfomaCreateRequest();
		detailRequest.setContractNo(requestDto.getContractNo());
		detailRequest.setTradeId(requestDto.getTradeId());
		detailRequest.setParts(requestDto.getParts());
		detailRequest.setTotalWeight(requestDto.getTotalWeight());
		detailRequest.setOrderDate(requestDto.getOrderDate());
		detailRequest.setDeadlineDays(requestDto.getDeadlineDays());
		detailRequest.setProformaIssueType(ProformaIssueType.LETTER_OF_CREDIT_OPENING);

		return new PerformaDetailGenerator(
				detailRequest,
				context.getTradeModel(),
				proformaContractService.getVat(jalaliYear),
				context.getGoodsModel(),
				jalaliYear,
				context.getGoodsBucketModel(),
				context.getSaleConditionModel());
	}

	// ==================== DETAIL GENERATION ====================

	private List<ProformaDetailModel> generatePerformaDetailList(PerformaDetailGenerator params) {
		PerfomaCreateRequest requestDto = params.requestDto();
		if (requestDto.getParts() == null || requestDto.getParts().isEmpty()) {
			throw new InternalSaleCustomException.ValidationException(ERR_WEIGHT_NOT_DEFINED);
		}
		List<String> serials = proformaSerialService.getProformaSerial(requestDto.getParts().size());

		List<ProformaDetailModel> detailModels = new ArrayList<>();

		for (int i = 0; i < requestDto.getParts().size(); i++) {
			ProformaGoodItemModel goodItem = generateProformaGoodItem(params, i);
			DetailTotals detailTotals = calculateDetailTotals(List.of(goodItem));

			ProformaDetailModel detailModel = buildDetailModel(params, serials.get(i), detailTotals, List.of(goodItem));
			goodItem.setProformaDetailModel(detailModel);
			detailModels.add(detailModel);
		}

		return detailModels;
	}

	private ProformaDetailModel buildDetailModel(
			PerformaDetailGenerator params,
			String performaNo,
			DetailTotals detailTotals,
			List<ProformaGoodItemModel> goodItems) {

		PerfomaCreateRequest requestDto = params.requestDto();

		return ProformaDetailModel.builder()
				.proformaGoodItemModels(new ArrayList<>(goodItems))
				.jalaaliYear(params.jalaliYear())
				.storageDeadline(params.saleConditionModel().getStorageDeadline())
				.storageCost(params.saleConditionModel().getStorageCost())
				.creditExpirePeriod(params.saleConditionModel().getCreditExpirePeriod())
				.shippingDeadline(params.saleConditionModel().getShippingDeadline())
				.paymentDeferral(params.saleConditionModel().getPaymentDeferral())
				.saleConditionId(params.saleConditionModel().getId())
				.goodsBucketId(params.goodsBucketModel().getId())
				.deadlineDays(requestDto.getDeadlineDays())
				.performaNo(performaNo)
				.performaDate(new Date())
				.totalAmount(detailTotals.totalAmount())
				.finalPrice(detailTotals.finalAmount())
				.vatAmount(detailTotals.vatAmount())
				.creditPart(detailTotals.creditPart())
				.saleType(SaleType.EXWORKS)
				.settlementType(SETTLEMENT_TYPE_DEFAULT)
				.proformaIssueType(ProformaIssueType.LETTER_OF_CREDIT_OPENING)
				.orderDate(requestDto.getOrderDate())
				.contractDate(params.tradeModel().getContractDate())
				.proformaReversalStatus(ProformaReversalStatus.NORMAL)
				.gamCertificateCount(0L)
				.extraBillOfExchangeAmount(EXTRA_BILL_PERCENT_DEFAULT)
				.build();
	}

	private ProformaGoodItemModel generateProformaGoodItem(PerformaDetailGenerator params, int rank) {
		Long tradeId = params.requestDto().getTradeId();
		String description = offerTextProcess.findDescriptionByTradId(tradeId);
		String lot = offerTextProcess.extractLotNumber(description);
		String cleanName = proformaContractService.processGoodName(tradeId);

		long quantity = params.requestDto().getParts().get(rank).longValue();

		CashGoodItemCalculation calc = calculateCashGoodItem(
				params.tradeModel(),
				params.goodsBucketModel(),
				params.vat(),
				(double) quantity,
				false,
				params.good().getId(),
				cleanName,
				lot);

		return buildGoodItemFromCalculation(calc);
	}

	// ==================== MASTER BUILDER ====================

	private ProformaMasterModel buildMasterModel(
			IMETradeModel tradeModel,
			GoodsModel goodsModel,
			CustomerModel customerModel,
			GoodsBucketModel goodsBucketModel,
			PerfomaCreateRequest requestDto,
			Totals totals,
			CashCreditPercentages percentages) {

		return ProformaMasterModel.builder()
				.contractNo(requestDto.getContractNo())
				.paymentCode(tradeModel.getPaymentCode())
				.processId(DEFAULT_PLACEHOLDER)
				.reversalProcessId(DEFAULT_PLACEHOLDER)
				.cashPercentage(percentages.cashPercentage())
				.creditPercentage(percentages.creditPercentage())
				.commissionPercentage(goodsBucketModel.getCommission())
				.deadlineDays(requestDto.getDeadlineDays())
				.customerId(customerModel.getId())
				.customerName(customerModel.getName())
				.nationalCode(customerModel.getNationalCode())
				.phone(customerModel.getPhone())
				.economicCode(customerModel.getEconomicCode())
				.registerNumber(customerModel.getRegisterNumber())
				.postCode(customerModel.getPostCode())
				.address(customerModel.getAddress())
				.totalCashAmount(totals.totalCashAmount())
				.totalQuantity(totals.totalQuantity())
				.totalCreditAmount(totals.totalCreditAmount())
				.creditPart(totals.totalCreditPart())
				.totalVatAmount(totals.totalVatAmount())
				.totalFinalAmount(totals.totalFinalAmount())
				.workflowApproveStatus(WorkflowApproveStatus.DRAFT)
				.proformaIssueType(ProformaIssueType.LETTER_OF_CREDIT_OPENING)
				.goodId(goodsModel.getId())
				.goodName(proformaContractService.processGoodName(tradeModel.getId()))
				.isProcessFinal(false)
				.isReversalProcessFinal(false)
				.contractDate(tradeModel.getContractDate())
				.tradeId(requestDto.getTradeId())
				.brokerId(Long.valueOf(tradeModel.getSellerBrokerCode()))
				.brokerName(tradeModel.getSellerBrokerPersianName())
				.brokerNationalCode(DEFAULT_PLACEHOLDER)
				.imeCommoditySymbol(tradeModel.getCommoditySymbol())
				.offerDescription(tradeModel.getOfferDescription())
				.settlementType(SETTLEMENT_TYPE_DEFAULT)
				.build();
	}

	// ==================== WORKFLOW & PERSISTENCE ====================

	private void startWorkflowProcess(ProformaMasterModel masterModel) {
		ProformaVariablesInput input = processVariableProvider.buildProformaVariablesInput(masterModel);
		var process = proformaProcessService.startProformaProcess(input);

		masterModel.setProcessId(process.getId());
		masterModel.setWorkflowApproveStatus(WorkflowApproveStatus.IN_PROGRESS);
	}

	private void saveDetailAndGoodItems(List<ProformaDetailModel> detailModels, Long masterId) {
		detailModels.forEach(detailModel -> {
			detailModel.setProformaMasterId(masterId);
			ProformaDetailModel savedDetail = proformaDetailRepository.saveAndFlush(detailModel);

			savedDetail.getProformaGoodItemModels().forEach(goodItem -> {
				goodItem.setProformaDetailId(savedDetail.getId());
				proformaGoodItemRepository.saveAndFlush(goodItem);
			});
		});
	}

	// ==================== VALIDATION ====================

	private void checkAccessAndIssueType(PerfomaCreateRequest requestDto) {
		if (requestDto.getProformaIssueType() != null
				&& requestDto.getProformaIssueType() != ProformaIssueType.LETTER_OF_CREDIT_OPENING) {
			throw new InternalSaleCustomException.ValidationException(ERR_ISSUE_TYPE_INVALID);
		}
		if (!proformaProcessService.canStartProcess()) {
			throw new InternalSaleCustomException.AccessDeniedException(ERR_PROFORMA_ACCESS_DENIED);
		}
	}
}

