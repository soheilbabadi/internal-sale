package com.nicico.internal.sales.proforma.service;

import com.nicico.internal.sales.customer.model.CustomerModel;
import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.goods.model.GoodsBucketModel;
import com.nicico.internal.sales.goods.model.GoodsModel;
import com.nicico.internal.sales.goods.special.service.OfferTextProcess;
import com.nicico.internal.sales.ime.trade.IMETradeModel;
import com.nicico.internal.sales.proforma.dto.*;
import com.nicico.internal.sales.proforma.enums.ProformaIssueType;
import com.nicico.internal.sales.proforma.enums.ProformaReversalStatus;
import com.nicico.internal.sales.proforma.enums.SettlementType;
import com.nicico.internal.sales.proforma.enums.WorkflowApproveStatus;
import com.nicico.internal.sales.proforma.model.ProformaDetailModel;
import com.nicico.internal.sales.proforma.model.ProformaGoodItemModel;
import com.nicico.internal.sales.proforma.model.ProformaMasterModel;
import com.nicico.internal.sales.proforma.repository.ProformaDetailRepository;
import com.nicico.internal.sales.proforma.repository.ProformaGoodItemRepository;
import com.nicico.internal.sales.proforma.repository.ProformaMasterRepository;
import com.nicico.internal.sales.reversal.dto.ProformaReversalCreateRequest;
import com.nicico.internal.sales.salecondition.model.SaleConditionModel;
import com.nicico.internal.sales.trade.model.TradeExtractModel;
import com.nicico.internal.sales.trade.repository.TradeExtractRepository;
import com.nicico.internal.sales.util.date.DateUtility;
import com.nicico.internal.sales.wf.detection.ExtraBillStepDetector;
import com.nicico.internal.sales.wf.dto.ProformaVariablesInput;
import com.nicico.internal.sales.wf.service.ProcessVariableProvider;
import com.nicico.internal.sales.wf.service.ProformaProcessService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import static com.nicico.internal.sales.proforma.service.ProformaModelHelper.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExtraBillProformaIssueServiceImpl implements ExtraBillProformaIssueService {
	private static final String ERR_PROFORMA_ACCESS_DENIED = "شما اجازه شروع فرایند صدور پیش فاکتور را ندارید";
	private static final String ERR_CONTRACT_NO_REQUIRED = "شماره قرارداد الزامی است";
	private static final String ERR_PROFORMA_NOT_FOUND = "پیش فاکتور برای شماره قرارداد %s یافت نشد";

	private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

	private final ProformaMasterRepository proformaMasterRepository;
	private final ProformaDetailRepository proformaDetailRepository;
	private final ProformaGoodItemRepository proformaGoodItemRepository;
	private final ProformaProcessService proformaProcessService;
	private final ProformaValidationService proformaValidationService;
	private final OfferTextProcess offerTextProcess;
	private final ProformaContractService proformaContractService;
	private final ProformaSerialService proformaSerialService;
	private final PreciousMetalProformaSupport preciousMetalProformaSupport;
	private final ExtraBillStepDetector extraBillStepDetector;
	private final TradeExtractRepository tradeExtractRepository;

	private final ProcessVariableProvider processVariableProvider;


	@Override
	@Transactional
	public String create(PerfomaCreateRequest requestDto) {
		log.debug("Creating extra bill proforma for tradeId: {}", requestDto.getTradeId());
		extraBillStepDetector.updateAllAcknowledgments();

		if (!proformaProcessService.canStartProcess()) {
			throw new InternalSaleCustomException.AccessDeniedException(ERR_PROFORMA_ACCESS_DENIED);
		}
		proformaValidationService.validateProformaData(requestDto);
		proformaValidationService.validateDate(requestDto);
		ProformaMasterModel model = createProformaMaster(requestDto);
		startWorkflowProcess(model);
		proformaMasterRepository.saveAndFlush(model);

		log.info("Extra bill proforma created successfully with contractNo: {}", model.getContractNo());
		return model.getContractNo().toString();
	}

	// ==================== PURE DETAIL GENERATION ====================

	@Override
	@Transactional(readOnly = true)
	public List<ProformaDetailModel> generatePureDetail(ProformaReversalCreateRequest requestDto) {
		log.debug("Generating pure extra bill detail for tradeId: {}", requestDto.getTradeId());

		int jalaliYear = resolveJalaliYear(requestDto);
		ProformaCreationContext context = proformaContractService.getProformaCreationData(
				requestDto.getTradeId(), null, jalaliYear);
		SaleConditionModel saleConditionModel = context.getSaleConditionModel();

		ProformaIssueType issueType = resolveIssueType(requestDto);

		PerformaDetailGenerator params = new PerformaDetailGenerator(
				toPureDetailRequest(requestDto, context.getTradeModel(), issueType),
				context.getTradeModel(),
				proformaContractService.getVat(jalaliYear),
				context.getGoodsModel(),
				jalaliYear,
				context.getGoodsBucketModel(),
				saleConditionModel);

		List<ProformaGoodItemModel> goodItems = usePreciousMetalCalculation(requestDto.getNetWeight())
				? generatePreciousGoodItems(params)
				: generateProformaGoodItemList(params, 0);
		DetailTotals detailTotals = calculateDetailTotals(goodItems);

		ProformaDetailModel detailModel = buildProformaDetailModel(
				goodItems,
				jalaliYear,
				saleConditionModel,
				saleConditionModel.getShippingDeadline(),
				proformaSerialService.getProformaSerial(1).get(0),
				new Date(),
				detailTotals,
				SettlementType.CASH.name(),
				issueType,
				requestDto.getOrderDate(),
				params.tradeModel().getContractDate(),
				ProformaReversalStatus.NORMAL,
				saleConditionModel.getExtraBillOfExchangePercent(),
				BigDecimal.ZERO,
				context.getGoodsBucketModel());

		calculateAndSetExtraAmount(detailModel, detailTotals.totalAmount(),
				saleConditionModel.getExtraBillOfExchangePercent());
		detailModel.setProformaIssueType(issueType);
		goodItems.forEach(item -> item.setProformaDetailModel(detailModel));

		return List.of(detailModel);
	}

	/**
	 * تولید آیتم کالای فلزات گرانبها با استفاده از محاسبه مشترک
	 * {@link PreciousMetalProformaSupport} بر اساس وزن خالص درخواست.
	 */
	private List<ProformaGoodItemModel> generatePreciousGoodItems(PerformaDetailGenerator params) {
		PreciousMetalDetailGenerator preciousParams = new PreciousMetalDetailGenerator(
				toPreciousRequest(params.requestDto()),
				params.tradeModel(),
				params.vat(),
				params.good(),
				params.jalaliYear(),
				proformaContractService.getCustomerModel(params.tradeModel().getBuyerNationalCode()),
				params.goodsBucketModel(),
				params.saleConditionModel());
		return preciousMetalProformaSupport.generateProformaGoodItemList(preciousParams);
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
	 * نوع پیش فاکتور: از درخواست؛ در غیر این صورت نوع پیش فاکتور برات.
	 */
	private ProformaIssueType resolveIssueType(ProformaReversalCreateRequest requestDto) {
		return requestDto.getProformaIssueType() != null
				? requestDto.getProformaIssueType()
				: ProformaIssueType.EXTRA_BILL_OF_EXCHANGE;
	}

	/**
	 * تبدیل درخواست به درخواست صدور پیش فاکتور معادل؛ یک ردیف با وزن خالص درخواست.
	 */
	private PerfomaCreateRequest toPureDetailRequest(ProformaReversalCreateRequest requestDto, IMETradeModel tradeModel, ProformaIssueType issueType) {
		BigDecimal weight = resolveWeight(requestDto, tradeModel);
		PerfomaCreateRequest request = new PerfomaCreateRequest();
		request.setContractNo(requestDto.getContractNo());
		request.setTradeId(requestDto.getTradeId());
		request.setTotalWeight(weight);
		request.setParts(List.of(weight));
		request.setProformaIssueType(issueType);
		request.setOrderDate(requestDto.getOrderDate());
		return request;
	}

	/**
	 * وزن/مقدار فروش: وزن خالص درخواست، در غیر این صورت مقدار قرارداد.
	 */
	private BigDecimal resolveWeight(ProformaReversalCreateRequest  requestDto, IMETradeModel tradeModel) {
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

	@Override
	@Transactional
	public ProformaResponseDto getDetailByContractNo(Long contractNo) {
		log.debug("Getting extra bill proforma detail and updating extra bill percent by contractNo: {}", contractNo);
		return updateProformaExtraBillPercent(contractNo);
	}

	@Transactional
	public ProformaMasterModel createProformaMaster(PerfomaCreateRequest requestDto) {
		log.debug("Creating extra bill proforma master for tradeId: {}", requestDto.getTradeId());

		ProformaModelResponse contractDetail = getContractDetail(requestDto);
		ProformaMasterModel masterModel = contractDetail.getMasterModel();
		masterModel.setContractNo(requestDto.getContractNo());
		setupFullRelationships(masterModel, contractDetail.getDetailModels());
		List<ProformaDetailModel> detailModels = distinctDetails(contractDetail.getDetailModels());
		syncMasterGoodNameFromDetails(masterModel, detailModels);
		proformaMasterRepository.save(masterModel);
		Long masterId = masterModel.getId();
		saveDetailAndGoodItems(detailModels, masterId);
		masterModel.setProformaDetailModelLists(detailModels);
		return masterModel;
	}

	private ProformaModelResponse getContractDetail(PerfomaCreateRequest requestDto) {
		log.debug("Getting contract detail for tradeId: {}", requestDto.getTradeId());

		int jalaliYear = DateUtility.getJalaliYear(requestDto.getOrderDate());
		ProformaCreationContext context = proformaContractService.getProformaCreationData(
				requestDto.getTradeId(), null, jalaliYear
		);

		IMETradeModel tradeModel = context.getTradeModel();
		GoodsModel goodsModel = context.getGoodsModel();
		GoodsBucketModel goodsBucketModel = context.getGoodsBucketModel();
		SaleConditionModel saleConditionModel = context.getSaleConditionModel();
		CustomerModel customerModel = context.getCustomerModel();

		PerformaDetailGenerator params = new PerformaDetailGenerator(
				requestDto,
				tradeModel,
				proformaContractService.getVat(jalaliYear),
				goodsModel,
				jalaliYear,
				goodsBucketModel,
				saleConditionModel
		);
		List<ProformaDetailModel> detailDtoList = generatePerformaDetailList(params, saleConditionModel);
		Totals totals = calculateTotals(detailDtoList);
		ProformaMasterModel masterModel = buildIssueMasterModel(
				tradeModel, goodsModel, customerModel, goodsBucketModel, requestDto, totals
		);

		setMasterForDetails(detailDtoList, masterModel);

		return ProformaModelResponse.builder()
				.masterModel(masterModel)
				.detailModels(detailDtoList)
				.build();
	}

	private List<ProformaDetailModel> generatePerformaDetailList(
			PerformaDetailGenerator params,
			SaleConditionModel saleConditionModel) {

		PerfomaCreateRequest requestDto = params.requestDto();
		Integer jalaliYear = params.jalaliYear();
		List<String> serial = proformaSerialService.getProformaSerial(requestDto.getParts().size());

		List<ProformaDetailModel> detailDtoList = new ArrayList<>();

		for (int i = 0; i < requestDto.getParts().size(); i++) {
			List<ProformaGoodItemModel> goodItem = generateProformaGoodItemList(params, i);

			DetailTotals detailTotals = calculateDetailTotals(goodItem);

			ProformaDetailModel detailModel = buildProformaDetailModel(
					goodItem,
					jalaliYear,
					saleConditionModel,
					requestDto.getDeadlineDays(),
					serial.get(i),
					new Date(),
					detailTotals,
					SettlementType.UNKNOWN.name(),
					requestDto.getProformaIssueType(),
					requestDto.getOrderDate(),
					params.tradeModel().getContractDate(),
					ProformaReversalStatus.NORMAL,
					saleConditionModel.getExtraBillOfExchangePercent(),
					BigDecimal.ZERO,
					params.goodsBucketModel()
			);

			calculateAndSetExtraAmount(detailModel, detailTotals.totalAmount(), saleConditionModel.getExtraBillOfExchangePercent());
			goodItem.forEach(item -> item.setProformaDetailModel(detailModel));
			detailDtoList.add(detailModel);
		}

		return detailDtoList.stream().toList();
	}

	private List<ProformaGoodItemModel> generateProformaGoodItemList(PerformaDetailGenerator params, int rank) {
		var tradeExtract = proformaContractService.getTradeModel(params.requestDto().getTradeId());
		String description = offerTextProcess.findDescriptionByPaymentCode(tradeExtract.getPaymentCode());
		String lot = offerTextProcess.extractLotNumber(description);

		String cleanName = processGoodName(params.good(), description);

		long quantity = params.requestDto().getParts().get(rank).longValue();

		CashGoodItemCalculation calc = calculateCashGoodItem(
				params.tradeModel(),
				params.goodsBucketModel(),
				params.vat(),
				(double) quantity,
				false,
				params.good().getId(),
				cleanName,
				lot
		);

		return List.of(buildGoodItemFromCalculation(calc));
	}



	private ExtraBillCalculationContext calculateExtraBillContext(BigDecimal totalPrice, BigDecimal extraPercent) {
		if (totalPrice == null) {
			totalPrice = BigDecimal.ZERO;
		}
		if (extraPercent == null) {
			extraPercent = BigDecimal.ZERO;
		}
		BigDecimal extraPercentRatio = extraPercent.divide(HUNDRED, 10, RoundingMode.HALF_UP);
		BigDecimal finalPrice = totalPrice.multiply(BigDecimal.ONE.add(extraPercentRatio)).setScale(2, RoundingMode.HALF_UP);
		BigDecimal extraAmount = finalPrice.subtract(totalPrice).setScale(2, RoundingMode.HALF_UP);

		return ExtraBillCalculationContext.builder()
				.totalPrice(totalPrice)
				.extraBillPercent(extraPercent)
				.extraPercentRatio(extraPercentRatio)
				.extraBillOfExchangeAmount(extraAmount)
				.finalPrice(finalPrice)
				.build();
	}


	private ExtraBillCalculationContext calculateAndSetExtraAmount(ProformaDetailModel detailModel, BigDecimal totalPrice, BigDecimal extraPercent) {
		ExtraBillCalculationContext context = calculateExtraBillContext(totalPrice, extraPercent);
		detailModel.setExtraBillOfExchangeAmount(context.getExtraBillOfExchangeAmount());
		detailModel.setExtraBillOfPercent(context.getExtraBillPercent());
		detailModel.setFinalPrice(context.getFinalPrice());
		detailModel.setGamCertificateCount(0L);
		detailModel.setDisputedDaysFee(BigDecimal.valueOf(3.58));
		detailModel.setProformaIssueType(ProformaIssueType.EXTRA_BILL_OF_EXCHANGE);
		return context;
	}


	@Override
	@Transactional
	public ProformaResponseDto updateProformaExtraBillPercent(Long contractNo) {
		log.debug("Updating proforma extra bill percent for contractNo: {}", contractNo);
		if (contractNo == null) {
			throw new InternalSaleCustomException.ValidationException(ERR_CONTRACT_NO_REQUIRED);
		}
		ProformaMasterModel masterModel = proformaMasterRepository.findFirstByContractNoOrderByIdDesc(contractNo)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(ERR_PROFORMA_NOT_FOUND.formatted(contractNo)));


		TradeExtractModel tradeExtract = tradeExtractRepository.findFirstByPaymentCodeOrderByIdDesc(masterModel.getPaymentCode())
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(ERR_PROFORMA_NOT_FOUND.formatted(contractNo)));


		SaleConditionModel saleConditionModel = proformaContractService.getSaleConditionModel(tradeExtract.getPaymentCode());
		return updateProformaExtraBillPercent(contractNo, saleConditionModel.getExtraBillOfExchangePercent());
	}


	@Transactional
	public ProformaResponseDto updateProformaExtraBillPercent(Long contractNo, BigDecimal newExtraBillPercent) {

		ProformaMasterModel masterModel = proformaMasterRepository.findFirstByContractNoOrderByIdDesc(contractNo)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(ERR_PROFORMA_NOT_FOUND.formatted(contractNo)));
		BigDecimal normalizedExtraPercent = newExtraBillPercent != null ? newExtraBillPercent : BigDecimal.ZERO;

		List<ProformaDetailModel> details = proformaDetailRepository.findAllByProformaMasterId(masterModel.getId());

		BigDecimal totalFinal = BigDecimal.ZERO;
		BigDecimal totalCashAmount = BigDecimal.ZERO;
		BigDecimal totalCreditAmount = BigDecimal.ZERO;
		BigDecimal totalCreditPart = BigDecimal.ZERO;
		BigDecimal totalVatAmount = BigDecimal.ZERO;
		BigDecimal totalQuantity = BigDecimal.ZERO;

		for (ProformaDetailModel detail : details) {
			List<ProformaGoodItemModel> goodItems = proformaGoodItemRepository.findAllByProformaDetailModel(detail);
			DetailTotals detailTotals = ProformaModelHelper.calculateDetailTotals(goodItems);

			goodItems.forEach(goodItem -> {
				BigDecimal updatedFinalAmount = calculateExtraBillContext(
						goodItem.getTotalAmount(),
						normalizedExtraPercent
				).getFinalPrice();
				goodItem.setFinalAmount(updatedFinalAmount);
			});
			proformaGoodItemRepository.saveAll(goodItems);

			detail.setTotalAmount(detailTotals.totalAmount());
			detail.setVatAmount(detailTotals.vatAmount());
			detail.setCreditPart(detailTotals.creditPart());
			calculateAndSetExtraAmount(detail, detailTotals.totalAmount(), normalizedExtraPercent);
			proformaDetailRepository.save(detail);

			totalCashAmount = totalCashAmount.add(detailTotals.cashAmount());
			totalCreditAmount = totalCreditAmount.add(detailTotals.creditAmount());
			totalCreditPart = totalCreditPart.add(detailTotals.creditPart());
			totalVatAmount = totalVatAmount.add(detailTotals.vatAmount());
			totalQuantity = totalQuantity.add(detailTotals.quantity());
			totalFinal = totalFinal.add(detail.getFinalPrice());
		}

		masterModel.setTotalCashAmount(totalCashAmount);
		masterModel.setTotalCreditAmount(totalCreditAmount);
		masterModel.setCreditPart(totalCreditPart);
		masterModel.setTotalVatAmount(totalVatAmount);
		masterModel.setTotalQuantity(totalQuantity);
		masterModel.setTotalFinalAmount(totalFinal);
		proformaMasterRepository.save(masterModel);

		return proformaContractService.getDetailById(masterModel.getId());
	}

	private void startWorkflowProcess(ProformaMasterModel masterModel) {
		ProformaVariablesInput input = processVariableProvider.buildProformaVariablesInput(masterModel);
		var process = proformaProcessService.startProformaProcess(input);
		masterModel.setProcessId(process.getId());
		masterModel.setWorkflowApproveStatus(WorkflowApproveStatus.IN_PROGRESS);
	}

	private void saveDetailAndGoodItems(List<ProformaDetailModel> detailModels, Long masterId) {
		detailModels.forEach(detailModel -> {
			detailModel.setProformaMasterId(masterId);
			proformaDetailRepository.save(detailModel);

			detailModel.getProformaGoodItemModels().stream().distinct()
					.forEach(goodItem -> {
						goodItem.setProformaDetailId(detailModel.getId());
						proformaGoodItemRepository.save(goodItem);
					});
		});
	}

}