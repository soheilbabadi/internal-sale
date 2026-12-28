package com.nicico.internal.sales.proforma.service;

import com.nicico.internal.sales.customer.model.CustomerModel;
import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.goods.model.GoodsBucketModel;
import com.nicico.internal.sales.goods.model.GoodsModel;
import com.nicico.internal.sales.ime.trade.IMETradeModel;
import com.nicico.internal.sales.ime.trade.IMETradeRepository;
import com.nicico.internal.sales.proforma.dto.CashDepositCreateRequest;
import com.nicico.internal.sales.proforma.dto.PreciousMetalDetailGenerator;
import com.nicico.internal.sales.proforma.dto.PreciousMetalProfomaCreateRequest;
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
import com.nicico.internal.sales.wf.service.ProcessVariableProvider;
import com.nicico.internal.sales.wf.service.ProformaProcessService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Date;
import java.util.List;

import static com.nicico.internal.sales.proforma.service.ProformaModelHelper.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class PreciousMetalExtraBillServiceImp implements PreciousMetalExtraBillService {

	private static final String MSG_PROCESS_ACCESS_DENIED = "شما اجازه شروع فرایند صدور پیش فاکتور را ندارید";
	private static final String MSG_TRADE_NOT_FOUND_DETAIL = "آگهی عرضه وجود ندارد";
	private static final String SETTLEMENT_TYPE_DEFAULT = SettlementType.UNKNOWN.name();
	private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

	private final ProformaMasterRepository proformaMasterRepository;
	private final ProformaContractService proformaContractService;
	private final ProformaSerialService proformaSerialService;
	private final PreciousMetalProformaSupport preciousMetalProformaSupport;
	private final ProformaProcessService proformaProcessService;
	private final ProformaValidationService proformaValidationService;
	private final ProformaDetailRepository proformaDetailRepository;
	private final ProformaGoodItemRepository proformaGoodItemRepository;
	private final IMETradeRepository tradeExtractRepository;
	private final ProcessVariableProvider processVariableProvider;

	// ==================== PUBLIC SERVICE METHODS ====================
	@Transactional
	@Override
	public String create(PreciousMetalProfomaCreateRequest requestDto) {
		log.debug("Creating precious metal proforma for tradeId: {}", requestDto.getTradeId());

		// اعتبارسنجی دسترسی
		if (!proformaProcessService.canStartProcess()) {
			throw new InternalSaleCustomException.AccessDeniedException(MSG_PROCESS_ACCESS_DENIED);
		}

		// اعتبارسنجی داده ها
		proformaValidationService.validateProformaData(requestDto);

		// ایجاد پیش فاکتور
		ProformaMasterModel model = createProformaMaster(requestDto);

		// شروع فرآیند
		startProformaProcess(model);

		// ذخیره نهایی
		proformaMasterRepository.saveAndFlush(model);

		log.info("Precious metal proforma created successfully with contractNo: {}", model.getContractNo());
		return model.getContractNo().toString();
	}

	// ==================== PURE DETAIL GENERATION ====================

	@Override
	@Transactional(readOnly = true)
	public List<ProformaDetailModel> generatePureDetail(CashDepositCreateRequest requestDto) {
		log.debug("Generating pure precious metal extra bill detail for tradeId: {}", requestDto.getTradeId());

		IMETradeModel imeTradeModel = tradeExtractRepository.findById(requestDto.getTradeId())
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(MSG_TRADE_NOT_FOUND_DETAIL));

		int jalaliYear = resolveJalaliYear(requestDto, imeTradeModel);
		IMETradeModel tradeModel = proformaContractService.getTradeModel(imeTradeModel.getPaymentCode());
		GoodsModel goodsModel = proformaContractService.findGoodsModelByCommodityCode(
				Long.valueOf(tradeModel.getCommodityCode()));
		SaleConditionModel saleConditionModel = proformaContractService.getSaleConditionModel(imeTradeModel.getPaymentCode());
		GoodsBucketModel goodsBucketModel = proformaContractService.getGoodBucketModel(imeTradeModel.getPaymentCode());

		PreciousMetalDetailGenerator params = preciousMetalProformaSupport.createDetailGenerator(
				toPureDetailRequest(requestDto, tradeModel, saleConditionModel),
				tradeModel, goodsModel, jalaliYear, goodsBucketModel, saleConditionModel);

		List<ProformaDetailModel> details = generatePerformaDetailList(params);
		details.forEach(detail -> applyDepositAmounts(detail, requestDto));

		return details;
	}

	/**
	 * مبلغ ردیف پیش فاکتور فیش واریزی: مبلغ کل بدون مالیات، مبلغ نهایی بر اساس نوع فیش
	 * (با مالیات / بدون مالیات) و مبلغ مالیات اختلاف این دو مبلغ است.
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
	}

	/**
	 * تبدیل درخواست فیش واریزی به درخواست صدور پیش فاکتور فلزات گرانبها؛ وزن خالص و وزن کل هر دو
	 * از وزن خالص درخواست پر می شود (فیش واریزی یک ردیف است) و نوع پیش فاکتور برات اضافی در نظر
	 * گرفته می شود تا درصد برات اضافی از شرایط فروش اعمال شود.
	 */
	private PreciousMetalProfomaCreateRequest toPureDetailRequest(
			CashDepositCreateRequest requestDto,
			IMETradeModel tradeModel,
			SaleConditionModel saleConditionModel) {
		BigDecimal weight = resolveWeight(requestDto, tradeModel);
		PreciousMetalProfomaCreateRequest request = new PreciousMetalProfomaCreateRequest();
		request.setContractNo(requestDto.getContractNo());
		request.setTradeId(requestDto.getTradeId());
		request.setTotalWeight(weight);
		request.setNetWeight(weight);
		request.setOrderDate(requestDto.getOrderDate());
		request.setDeadlineDays(saleConditionModel.getShippingDeadline());
		request.setProformaIssueType(ProformaIssueType.EXTRA_BILL_OF_EXCHANGE);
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
	private int resolveJalaliYear(CashDepositCreateRequest requestDto, IMETradeModel tradeModel) {
		if (requestDto.getOrderDate() != null) {
			return DateUtility.getJalaliYear(requestDto.getOrderDate());
		}
		String contractDate = tradeModel != null ? tradeModel.getContractDate() : null;
		if (contractDate != null && contractDate.matches("\\d{4}/\\d{2}/\\d{2}")) {
			return DateUtility.extractPersianDateParts(contractDate)[0];
		}
		return DateUtility.getJalaliYear(null);
	}

	private ProformaMasterModel createProformaMaster(PreciousMetalProfomaCreateRequest requestDto) {
		log.debug("Creating proforma master for precious metal");

		// دریافت جزئیات قرارداد
		ProformaModelResponse contractDetail = getContractDetail(requestDto);
		ProformaMasterModel masterModel = contractDetail.getMasterModel();

		// تنظیم شماره قرارداد از درخواست
		masterModel.setContractNo(requestDto.getContractNo());

		// حذف تکراری ها و تنظیم لیست جزئیات
		List<ProformaDetailModel> detailList = distinctDetails(contractDetail.getDetailModels());
		masterModel.setProformaDetailModelLists(detailList);
		syncMasterGoodNameFromDetails(masterModel, detailList);

		// ذخیره Master
		masterModel = proformaMasterRepository.saveAndFlush(masterModel);

		// ذخیره جزئیات و GoodItem ها با استفاده از ID مستر
		saveDetailAndGoodItems(masterModel.getId(), detailList,
				detailList.stream()
						.flatMap(d -> d.getProformaGoodItemModels().stream())
						.toList());

		log.info("Proforma master created successfully with id: {}", masterModel.getId());
		return masterModel;
	}

	private ProformaModelResponse getContractDetail(PreciousMetalProfomaCreateRequest requestDto) {
		log.debug("Getting contract detail for precious metal, tradeId: {}", requestDto.getTradeId());

		// دریافت اطلاعات TradeExtract و TradeModel مشابه ExtraBillProformaIssueServiceImpl
		IMETradeModel imeTradeModel = tradeExtractRepository.findById(requestDto.getTradeId())
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(MSG_TRADE_NOT_FOUND_DETAIL));

		int jalaliYear = DateUtility.getJalaliYear(requestDto.getOrderDate());

		// استفاده از ProformaContractService برای دریافت اطلاعات
		IMETradeModel tradeModel = proformaContractService.getTradeModel(imeTradeModel.getPaymentCode());
		GoodsModel goodsModel = proformaContractService.findGoodsModelByCommodityCode(Long.valueOf(tradeModel.getCommodityCode()));
		SaleConditionModel saleConditionModel = proformaContractService.getSaleConditionModel(imeTradeModel.getPaymentCode());
		GoodsBucketModel goodsBucketModel = proformaContractService.getGoodBucketModel(imeTradeModel.getPaymentCode());
		CustomerModel customerModel = proformaContractService.getCustomerModel(imeTradeModel.getBuyerNationalCode());

		// ایجاد پارامترها
		PreciousMetalDetailGenerator params = preciousMetalProformaSupport.createDetailGenerator(
				requestDto, tradeModel, goodsModel, jalaliYear,
				goodsBucketModel, saleConditionModel
		);

		// تولید جزئیات
		List<ProformaDetailModel> detailDtoList = generatePerformaDetailList(params);

		// محاسبه مجموع ها
		Totals totals = calculateTotals(detailDtoList);

		// ساخت Master
		ProformaMasterModel masterModel = buildPreciousMetalMasterModel(
				Long.valueOf(tradeModel.getContractNo()),
				tradeModel.getPaymentCode(),
				tradeModel, goodsModel, customerModel,
				goodsBucketModel, totals, requestDto.getDeadlineDays(),
				requestDto.getTradeId(), params.tradeModel().getContractDate(),
				requestDto.getProformaIssueType(), SETTLEMENT_TYPE_DEFAULT
		);

		// تنظیم روابط
		setupFullRelationships(masterModel, detailDtoList);

		log.info("Contract detail retrieved successfully");
		return ProformaModelResponse.builder()
				.masterModel(masterModel)
				.detailModels(detailDtoList)
				.build();
	}

	/**
	 * شروع فرآیند برای پیش فاکتور
	 */
	private void startProformaProcess(ProformaMasterModel model) {
		var input = processVariableProvider.buildProformaVariablesInput(model);
		var process = proformaProcessService.startProformaProcess(input);
		model.setProcessId(process.getId());
		model.setWorkflowApproveStatus(WorkflowApproveStatus.IN_PROGRESS);
		model.setIsProcessFinal(false);
		model.setIsReversalProcessFinal(false);
	}

	private void saveDetailAndGoodItems(Long masterId, List<ProformaDetailModel> details, List<ProformaGoodItemModel> goodItems) {
		if (details != null && !details.isEmpty()) {
			details.forEach(detail -> {
				detail.setProformaMasterId(masterId);
				proformaDetailRepository.save(detail);

				if (detail.getProformaGoodItemModels() != null) {
					detail.getProformaGoodItemModels().forEach(goodItem -> {
						goodItem.setProformaDetailId(detail.getId());

						proformaGoodItemRepository.save(goodItem);
					});
				}
			});
		} else if (goodItems != null && !goodItems.isEmpty()) {
			proformaGoodItemRepository.saveAll(goodItems);
		}
	}

	/**
	 * تولید لیست Detail (مشابه ExtraBillProformaIssueServiceImpl)
	 */
	private List<ProformaDetailModel> generatePerformaDetailList(PreciousMetalDetailGenerator params) {
		List<String> serial = proformaSerialService.getProformaSerial(1);

		// تولید GoodItems terlebih dahulu
		List<ProformaGoodItemModel> goodItems = preciousMetalProformaSupport.generateProformaGoodItemList(params);

		// محاسبه مجموع ها
		DetailTotals detailTotals = calculateDetailTotals(goodItems);

		// ساخت DetailModel
		ProformaDetailModel detailModel = buildProformaDetailModel(
				goodItems,
				params.jalaliYear(),
				params.saleConditionModel(),
				params.requestDto().getDeadlineDays(),
				serial.get(0),
				new Date(),
				detailTotals,
				SETTLEMENT_TYPE_DEFAULT,
				ProformaIssueType.LETTER_OF_CREDIT_OPENING,
				params.requestDto().getOrderDate(),
				params.tradeModel().getContractDate(),
				ProformaReversalStatus.NORMAL,
				BigDecimal.ZERO,
				BigDecimal.ZERO
				,
				params.goodsBucketModel()
		);

		// تنظیم رابطه GoodItem به Detail
		goodItems.forEach(goodItem -> goodItem.setProformaDetailModel(detailModel));

		// محاسبه و تنظیم مبلغ اضافی (استفاده از متد مشترک)
		calculateAndSetExtraAmount(
				detailModel,
				params.requestDto().getProformaIssueType(),
				detailTotals.finalAmount(),
				params.saleConditionModel()
		);

		return List.of(detailModel);
	}

	/**
	 * Calculates and sets extra amount fields based on proforma issue type and sale conditions.
	 * Aligns with ExtraBillProformaIssueServiceImpl logic to support both GAM_BONDS and EXTRA_BILL_OF_EXCHANGE.
	 */

	private void calculateAndSetExtraAmount(
			ProformaDetailModel detailModel,
			ProformaIssueType issueType,
			BigDecimal totalPrice,
			SaleConditionModel saleConditionModel) {

		if (saleConditionModel == null) {
			return;
		}

		// Determine percent based on issue type (similar to ExtraBillProformaIssueServiceImpl)
		BigDecimal extraPercent = null;
		if (ProformaIssueType.GAM_BONDS == issueType) {
			extraPercent = saleConditionModel.getExtraGamCertificatePercent();
		} else if (ProformaIssueType.EXTRA_BILL_OF_EXCHANGE == issueType) {
			extraPercent = saleConditionModel.getExtraBillOfExchangePercent();
		}

		if (extraPercent != null && extraPercent.compareTo(BigDecimal.ZERO) > 0) {
			// Calculate Final Price: Base * (1 + percent/100)
			BigDecimal factor = BigDecimal.ONE.add(
					extraPercent.divide(HUNDRED, 10, RoundingMode.HALF_UP)
			);
			BigDecimal finalPrice = totalPrice.multiply(factor).setScale(2, RoundingMode.HALF_UP);
			BigDecimal extraAmount = finalPrice.subtract(totalPrice).setScale(2, RoundingMode.HALF_UP);

			// Set common fields
			detailModel.setFinalPrice(finalPrice);
			detailModel.setExtraBillOfPercent(extraPercent);
			detailModel.setDisputedDaysFee(BigDecimal.valueOf(3.58));
			detailModel.setExtraBillOfExchangeAmount(extraAmount);
		}
	}

}