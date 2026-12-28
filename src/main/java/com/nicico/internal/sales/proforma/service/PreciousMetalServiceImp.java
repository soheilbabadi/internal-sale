package com.nicico.internal.sales.proforma.service;

import com.nicico.internal.sales.customer.model.CustomerModel;
import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.goods.model.GoodsBucketModel;
import com.nicico.internal.sales.goods.model.GoodsModel;
import com.nicico.internal.sales.goods.special.repository.PreciousMetalRepository;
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
import com.nicico.internal.sales.wf.dto.ProformaVariablesInput;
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
public class PreciousMetalServiceImp implements PreciousMetalService {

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
	private final IMETradeRepository imeTradeRepository;
	private final PreciousMetalRepository preciousMetalRepository;
	private final PreciousMetalExtraBillService preciousMetalExtraBillService;
	private final ProcessVariableProvider processVariableProvider;

	@Override
	@Transactional
	public String create(PreciousMetalProfomaCreateRequest requestDto) {
		log.debug("Creating precious metal proforma for tradeId: {}", requestDto.getTradeId());
		// Check if EXTRA_BILL_OF_EXCHANGE type, delegate to extra bill service
		if (requestDto.getProformaIssueType() == ProformaIssueType.EXTRA_BILL_OF_EXCHANGE) {
			log.debug("Delegating to PreciousMetalExtraBillService for EXTRA_BILL_OF_EXCHANGE");
			return preciousMetalExtraBillService.create(requestDto);
		}
		// اعتبارسنجی دسترسی
		if (!proformaProcessService.canStartProcess()) {
			throw new InternalSaleCustomException.AccessDeniedException(MSG_PROCESS_ACCESS_DENIED);
		}

		// اعتبارسنجی داده ها
		proformaValidationService.validateProformaData(requestDto);

		// ایجاد پیش فاکتور
		ProformaMasterModel model = createProformaMaster(requestDto);

		// شروع فرآیند
		startWorkflowProcess(model);

		// ذخیره نهایی
		proformaMasterRepository.saveAndFlush(model);

		log.info("Precious metal proforma created successfully with contractNo: {}", model.getContractNo());
		return model.getContractNo().toString();
	}

	// ==================== PURE DETAIL GENERATION ====================

	@Override
	@Transactional(readOnly = true)
	public List<ProformaDetailModel> generatePureDetail(CashDepositCreateRequest requestDto) {
		log.debug("Generating pure precious metal detail for tradeId: {}", requestDto.getTradeId());

		IMETradeModel imeTradeModel = findTradeExtract(requestDto.getTradeId());

		int jalaliYear = resolveJalaliYear(requestDto, imeTradeModel);
		GoodsModel goodsModel = proformaContractService.findGoodsModelByCommodityCode(
				Long.valueOf(imeTradeModel.getCommodityCode()));
		SaleConditionModel saleConditionModel = proformaContractService.getSaleConditionModel(imeTradeModel.getPaymentCode());
		GoodsBucketModel goodsBucketModel = proformaContractService.getGoodBucketModel(imeTradeModel.getPaymentCode());

		PreciousMetalDetailGenerator params = preciousMetalProformaSupport.createDetailGenerator(
				toPureDetailRequest(requestDto, imeTradeModel, saleConditionModel),
				imeTradeModel, goodsModel, jalaliYear, goodsBucketModel, saleConditionModel);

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
	 * از وزن خالص درخواست پر می شود چون فیش واریزی یک ردیف است.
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
		request.setProformaIssueType(ProformaIssueType.CASH_DEPOSIT_RECEIPT);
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

	@Transactional
	@Override
	public ProformaMasterModel createProformaMaster(PreciousMetalProfomaCreateRequest requestDto) {
		log.debug("Creating proforma master for precious metal");

		// دریافت جزئیات قرارداد
		ProformaModelResponse contractDetail = getContractDetail(requestDto);
		ProformaMasterModel masterModel = contractDetail.getMasterModel();

		// حذف تکراری ها و تنظیم لیست جزئیات
		List<ProformaDetailModel> detailList = distinctDetails(contractDetail.getDetailModels());
		masterModel.setProformaDetailModelLists(detailList);
		syncMasterGoodNameFromDetails(masterModel, detailList);

		// ذخیره Master
		masterModel = proformaMasterRepository.save(masterModel);
		// ذخیره جزئیات و GoodItem ها
		saveDetailAndGoodItems(detailList, masterModel.getId());

		log.info("Proforma master created successfully with id: {}", masterModel.getId());
		return masterModel;
	}

	@Override
	public ProformaModelResponse getContractDetail(PreciousMetalProfomaCreateRequest requestDto) {
		log.debug("Getting contract detail for precious metal, tradeId: {}", requestDto.getTradeId());

		// یافتن اطلاعات
		IMETradeModel imeTradeModel = findTradeExtract(requestDto.getTradeId());


		// اعتبارسنجی
		proformaValidationService.validateProformaData(requestDto);

		// دریافت اطلاعات مورد نیاز
		int jalaliYear = DateUtility.getJalaliYear(requestDto.getOrderDate());
		GoodsModel goodsModel = proformaContractService.findGoodsModelByCommodityCode(Long.valueOf(imeTradeModel.getCommodityCode()));
		SaleConditionModel saleConditionModel = proformaContractService.getSaleConditionModel(imeTradeModel.getPaymentCode());
		GoodsBucketModel goodsBucketModel = proformaContractService.getGoodBucketModel(imeTradeModel.getPaymentCode());
		CustomerModel customerModel = proformaContractService.getCustomerModel(imeTradeModel.getBuyerNationalCode());

		// ایجاد پارامترها
		PreciousMetalDetailGenerator params = preciousMetalProformaSupport.createDetailGenerator(
				requestDto, imeTradeModel, goodsModel, jalaliYear,
				goodsBucketModel, saleConditionModel
		);

		// تولید جزئیات
		List<ProformaDetailModel> detailDtoList = generatePerformaDetailList(params);

		// محاسبه مجموع ها
		Totals totals = calculateTotals(detailDtoList);

		// ساخت Master
		ProformaMasterModel masterModel = buildPreciousMetalMasterModel(
				Long.valueOf(imeTradeModel.getContractNo()),
				imeTradeModel.getPaymentCode(),
				imeTradeModel, goodsModel, customerModel,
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

	@Override
	public boolean isPreciousMetalByPaymentCode(String paymentCode) {
		try {
			GoodsModel good = proformaContractService.getGoodsModel(paymentCode);
			return preciousMetalRepository.existsById(good.getId());
		} catch (Exception e) {
			log.warn("Error checking precious metal by paymentCode: {}", paymentCode, e);
			return false;
		}
	}

	/**
	 * شروع فرآیند برای پیش فاکتور
	 */
	private void startWorkflowProcess(ProformaMasterModel masterModel) {
		ProformaVariablesInput input = processVariableProvider.buildProformaVariablesInput(masterModel);

		var process = proformaProcessService.startProformaProcess(input);
		masterModel.setProcessId(process.getId());
		masterModel.setWorkflowApproveStatus(WorkflowApproveStatus.IN_PROGRESS);
		masterModel.setIsProcessFinal(false);
		masterModel.setIsReversalProcessFinal(false);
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

	/**
	 * تولید لیست Detail
	 */
	private List<ProformaDetailModel> generatePerformaDetailList(PreciousMetalDetailGenerator params) {
		List<String> serial = proformaSerialService.getProformaSerial(1);

		// 1. تولید آیتم های کالا


		List<ProformaGoodItemModel> goodItems = preciousMetalProformaSupport.generateProformaGoodItemList(params);

		// 2. محاسبه مجموع های Detail
		DetailTotals detailTotals = calculateDetailTotals(goodItems);

		// 3. ساخت DetailModel
		ProformaDetailModel detailModel = buildProformaDetailModel(
				goodItems,
				params.jalaliYear(),
				params.saleConditionModel(),
				params.requestDto().getDeadlineDays(),
				serial.get(0),
				new Date(),
				detailTotals,
				SETTLEMENT_TYPE_DEFAULT,
				params.requestDto().getProformaIssueType(),
				params.requestDto().getOrderDate(),
				params.tradeModel().getContractDate(),
				ProformaReversalStatus.NORMAL,
				params.saleConditionModel().getExtraBillOfExchangePercent(),
				BigDecimal.ZERO // مقدار موقت، بعداً محاسبه می شود
				,
				params.goodsBucketModel()
		);

		// 4. محاسبه مبلغ اضافی و مبلغ نهایی
		calculateAndSetExtraAmount(
				detailModel,
				params.requestDto().getProformaIssueType(),
				detailTotals.totalAmount(),
				params.saleConditionModel()
		);

		// 5. تنظیم رابطه بین GoodItem و Detail
		goodItems.forEach(item -> item.setProformaDetailModel(detailModel));

		return List.of(detailModel);
	}

	/**
	 * تولید GoodItem
	 */

	/**
	 * تولید GoodItem تکی
	 */
	// ==================== REPOSITORY FINDER METHODS ====================

	/**
	 * یافتن TradeExtract
	 */
	private IMETradeModel findTradeExtract(Long tradeId) {
		return imeTradeRepository.findById(tradeId)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(MSG_TRADE_NOT_FOUND_DETAIL));
	}

	/**
	 * محاسبه و تنظیم مبلغ اضافی بر اساس نوع پیش فاکتور
	 */
	private void calculateAndSetExtraAmount(
			ProformaDetailModel detailModel,
			ProformaIssueType issueType,
			BigDecimal totalPrice,
			SaleConditionModel saleConditionModel) {

		// دریافت درصد اضافی
		BigDecimal extraPercent = BigDecimal.ZERO;
		if (issueType == ProformaIssueType.GAM_BONDS) {
			extraPercent = saleConditionModel.getExtraGamCertificatePercent() != null ?
					saleConditionModel.getExtraGamCertificatePercent() : BigDecimal.ZERO;
		} else if (issueType == ProformaIssueType.EXTRA_BILL_OF_EXCHANGE) {
			extraPercent = saleConditionModel.getExtraBillOfExchangePercent() != null ?
					saleConditionModel.getExtraBillOfExchangePercent() : BigDecimal.ZERO;
		}

		// محاسبه مبلغ نهایی با همان فرمول ExportDocService: totalPrice * (1 + percent/100)
		BigDecimal factor = BigDecimal.ONE.add(
				extraPercent.divide(HUNDRED, 10, RoundingMode.HALF_UP)
		);
		BigDecimal finalPrice = totalPrice.multiply(factor).setScale(2, RoundingMode.HALF_UP);
		BigDecimal extraAmount = finalPrice.subtract(totalPrice).setScale(2, RoundingMode.HALF_UP);

		// تنظیم مقادیر
		// برای EXTRA_BILL مقدار فیلد amount باید «مبلغ نهایی با اضافه درصد» باشد.
		detailModel.setExtraBillOfExchangeAmount(
				issueType == ProformaIssueType.EXTRA_BILL_OF_EXCHANGE ? finalPrice : extraAmount
		);
		detailModel.setExtraBillOfPercent(extraPercent);
		detailModel.setDisputedDaysFee(BigDecimal.valueOf(3.58));
		detailModel.setFinalPrice(finalPrice);

		// محاسبه تعداد اوراق گام (فقط برای نوع GAM_BONDS)
		if (issueType == ProformaIssueType.GAM_BONDS) {
			Long gamCount = finalPrice.divide(BigDecimal.valueOf(1_000_000), 0, RoundingMode.UP).longValue();
			detailModel.setGamCertificateCount(gamCount);
		}
	}
}