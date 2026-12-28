package com.nicico.internal.sales.proforma.service;

import com.nicico.internal.sales.customer.model.CustomerModel;
import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.goods.model.GoodsBucketModel;
import com.nicico.internal.sales.goods.model.GoodsModel;
import com.nicico.internal.sales.goods.special.service.OfferTextProcess;
import com.nicico.internal.sales.ime.trade.IMETradeModel;
import com.nicico.internal.sales.proforma.dto.CashDepositCreateRequest;
import com.nicico.internal.sales.proforma.dto.PerfomaCreateRequest;
import com.nicico.internal.sales.proforma.dto.ProformaCreationContext;
import com.nicico.internal.sales.proforma.dto.PerformaDetailGenerator;
import com.nicico.internal.sales.proforma.dto.ProformaModelResponse;
import com.nicico.internal.sales.proforma.enums.DepositSlipType;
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
import com.nicico.internal.sales.salecondition.model.SaleConditionModel;
import com.nicico.internal.sales.util.date.DateUtility;
import com.nicico.internal.sales.wf.detection.GaamStepDetector;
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
public class GaamBoundProformaIssueServiceImpl implements GaamBoundProformaIssueService {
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
	private final ProcessVariableProvider processVariableProvider;
	private final GaamStepDetector gaamStepDetector;

	@Override
	@Transactional
	public String create(PerfomaCreateRequest requestDto) {
		gaamStepDetector.updateAllAcknowledgments();
		log.debug("Creating Gaam bound proforma for tradeId: {}", requestDto.getTradeId());

		if (!proformaProcessService.canStartProcess()) {
			throw new InternalSaleCustomException.AccessDeniedException(ERR_PROFORMA_ACCESS_DENIED);
		}

		proformaValidationService.validateProformaData(requestDto);
		proformaValidationService.validateDate(requestDto);

		ProformaMasterModel model = createProformaMaster(requestDto);
		startWorkflowProcess(model);
		proformaMasterRepository.saveAndFlush(model);

		log.info("Gaam bound proforma created successfully with contractNo: {}", model.getContractNo());
		return model.getContractNo().toString();
	}

	// ==================== PURE DETAIL GENERATION ====================

	@Override
	@Transactional(readOnly = true)
	public List<ProformaDetailModel> generatePureDetail(CashDepositCreateRequest requestDto) {
		log.debug("Generating pure Gaam bound detail for tradeId: {}", requestDto.getTradeId());

		int jalaliYear = resolveJalaliYear(requestDto);
		ProformaCreationContext context = proformaContractService.getProformaCreationData(
				requestDto.getTradeId(), null, jalaliYear);
		SaleConditionModel saleConditionModel = context.getSaleConditionModel();

		PerformaDetailGenerator params = new PerformaDetailGenerator(
				toPureDetailRequest(requestDto, context.getTradeModel()),
				context.getTradeModel(),
				proformaContractService.getVat(jalaliYear),
				context.getGoodsModel(),
				jalaliYear,
				context.getGoodsBucketModel(),
				saleConditionModel);

		List<ProformaGoodItemModel> goodItems = generateProformaGoodItemList(params, 0);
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
				ProformaIssueType.CASH_DEPOSIT_RECEIPT,
				requestDto.getOrderDate(),
				params.tradeModel().getContractDate(),
				ProformaReversalStatus.NORMAL,
				saleConditionModel.getExtraGamCertificatePercent(),
				BigDecimal.ZERO,
				context.getGoodsBucketModel());

		calculateAndSetExtraAmount(detailModel, detailTotals.totalAmount(), saleConditionModel);
		applyDepositAmounts(detailModel, requestDto);
		goodItems.forEach(item -> item.setProformaDetailModel(detailModel));

		return List.of(detailModel);
	}

	/**
	 * مبلغ ردیف پیش فاکتور فیش واریزی: مبلغ کل بدون مالیات، مبلغ نهایی بر اساس نوع فیش
	 * (با مالیات / بدون مالیات) و مبلغ مالیات اختلاف این دو مبلغ است و تعداد اوراق گام نیز
	 * بر اساس همین مبلغ نهایی محاسبه می شود.
	 * اگر مبالغ فیش در درخواست نیامده باشد، مقادیر محاسبه شده از اقلام کالا حفظ می شود.
	 */
	private void applyDepositAmounts(ProformaDetailModel detailModel, CashDepositCreateRequest requestDto) {
		detailModel.setProformaIssueType(ProformaIssueType.CASH_DEPOSIT_RECEIPT);
		detailModel.setSettlementType(SettlementType.CASH.name());

		BigDecimal amountWithoutTax = requestDto.getCashDepositAmountWithoutTax();
		BigDecimal amountWithTax = requestDto.getCashDepositAmountWithTax();
		if (amountWithoutTax == null && amountWithTax == null) {
			return;
		}

		BigDecimal vatAmount = (amountWithTax != null && amountWithoutTax != null)
				? amountWithTax.subtract(amountWithoutTax)
				: BigDecimal.ZERO;
		BigDecimal finalPrice = requestDto.getDepositSlipType() == DepositSlipType.WITH_TAX
				? amountWithTax
				: amountWithoutTax;
		if (finalPrice == null) {
			finalPrice = amountWithTax != null ? amountWithTax : amountWithoutTax;
		}

		detailModel.setVatAmount(vatAmount);
		detailModel.setTotalAmount(amountWithoutTax != null ? amountWithoutTax : finalPrice.subtract(vatAmount));
		detailModel.setFinalPrice(finalPrice);
		detailModel.setGamCertificateCount(
				finalPrice.divide(BigDecimal.valueOf(1_000_000), 0, RoundingMode.UP).longValue());
	}

	/**
	 * تبدیل درخواست فیش واریزی به درخواست صدور پیش فاکتور معادل؛ فیش واریزی یک ردیف با
	 * وزن خالص درخواست است.
	 */
	private PerfomaCreateRequest toPureDetailRequest(CashDepositCreateRequest requestDto, IMETradeModel tradeModel) {
		BigDecimal weight = resolveWeight(requestDto, tradeModel);
		PerfomaCreateRequest request = new PerfomaCreateRequest();
		request.setContractNo(requestDto.getContractNo());
		request.setTradeId(requestDto.getTradeId());
		request.setTotalWeight(weight);
		request.setParts(List.of(weight));
		request.setProformaIssueType(ProformaIssueType.CASH_DEPOSIT_RECEIPT);
		request.setOrderDate(requestDto.getOrderDate());
		return request;
	}

	/**
	 * وزن/مقدار فروش: وزن خالص درخواست، در غیر این صورت مقدار قرارداد.
	 */
	private BigDecimal resolveWeight(CashDepositCreateRequest requestDto, IMETradeModel tradeModel) {
		if (requestDto.getNetWeight() != null) {
			return requestDto.getNetWeight();
		}
		if (tradeModel != null && tradeModel.getUnitCount() != null) {
			return BigDecimal.valueOf(tradeModel.getUnitCount());
		}
		return BigDecimal.ZERO;
	}

	/**
	 * سال مالی: بر اساس تاریخ سفارش درخواست و در صورت نبود آن بر اساس سال تاریخ قرارداد.
	 */
	private int resolveJalaliYear(CashDepositCreateRequest requestDto) {
		if (requestDto.getOrderDate() != null) {
			return DateUtility.getJalaliYear(requestDto.getOrderDate());
		}
		String contractDate = proformaContractService.getTradeModel(requestDto.getTradeId()).getContractDate();
		if (contractDate != null && contractDate.length() >= 4) {
			return Integer.parseInt(contractDate.substring(0, 4));
		}
		return DateUtility.getJalaliYear(null);
	}

	// ==================== PROFORMA MASTER CREATION ====================

	@Transactional
	public ProformaMasterModel createProformaMaster(PerfomaCreateRequest requestDto) {
		log.debug("Creating Gaam bound proforma master for tradeId: {}", requestDto.getTradeId());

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
		SaleConditionModel saleConditionModel = context.getSaleConditionModel();
		GoodsBucketModel goodsBucketModel = context.getGoodsBucketModel();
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
		return ProformaModelResponse.builder().masterModel(masterModel).detailModels(detailDtoList).build();
	}

	private List<ProformaDetailModel> generatePerformaDetailList(PerformaDetailGenerator params, SaleConditionModel saleConditionModel) {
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
					saleConditionModel.getExtraGamCertificatePercent(),
					BigDecimal.ZERO,
					params.goodsBucketModel()
			);
			calculateAndSetExtraAmount(detailModel, detailTotals.totalAmount(), saleConditionModel);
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

	private void calculateAndSetExtraAmount(
			ProformaDetailModel detailModel,
			BigDecimal totalPrice,
			SaleConditionModel saleConditionModel) {
		BigDecimal extraPercent = saleConditionModel.getExtraGamCertificatePercent() != null
				? saleConditionModel.getExtraGamCertificatePercent()
				: BigDecimal.ZERO;
		calculateAndSetExtraAmount(detailModel, totalPrice, extraPercent);
	}

	private void calculateAndSetExtraAmount(
			ProformaDetailModel detailModel,
			BigDecimal totalPrice,
			BigDecimal extraPercent) {
		BigDecimal normalizedTotalPrice = totalPrice != null ? totalPrice : BigDecimal.ZERO;
		BigDecimal normalizedExtraPercent = extraPercent != null ? extraPercent : BigDecimal.ZERO;
		BigDecimal factor = BigDecimal.ONE.add(normalizedExtraPercent.divide(HUNDRED, 10, RoundingMode.HALF_UP));
		BigDecimal finalPrice = normalizedTotalPrice.multiply(factor).setScale(2, RoundingMode.HALF_UP);
		BigDecimal extraAmount = finalPrice.subtract(normalizedTotalPrice).setScale(2, RoundingMode.HALF_UP);
		detailModel.setExtraBillOfExchangeAmount(extraAmount);
		detailModel.setExtraBillOfPercent(normalizedExtraPercent);
		detailModel.setFinalPrice(finalPrice);
		detailModel.setDisputedDaysFee(BigDecimal.valueOf(3.58));
		Long gamCount = finalPrice.divide(BigDecimal.valueOf(1_000_000), 0, RoundingMode.UP).longValue();
		detailModel.setGamCertificateCount(gamCount);
	}


	private void startWorkflowProcess(ProformaMasterModel model) {
		var input = processVariableProvider.buildProformaVariablesInput(model);
		var process = proformaProcessService.startProformaProcess(input);
		model.setProcessId(process.getId());
		model.setWorkflowApproveStatus(WorkflowApproveStatus.IN_PROGRESS);
	}

	private void saveDetailAndGoodItems(List<ProformaDetailModel> detailModels, Long masterId) {
		detailModels.forEach(detailModel -> {
			detailModel.setProformaMasterId(masterId);
			proformaDetailRepository.save(detailModel);
			detailModel.getProformaGoodItemModels().stream()
					.distinct()
					.forEach(goodItem -> {
						goodItem.setProformaDetailId(detailModel.getId());
						proformaGoodItemRepository.save(goodItem);
					});
		});
	}
}