package com.nicico.internal.sales.proforma.service.cash;

import com.nicico.internal.sales.broker.repository.BrokerRepository;
import com.nicico.internal.sales.customer.model.CustomerModel;
import com.nicico.internal.sales.customer.repository.CustomerRepository;
import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.goods.model.GoodsBucketModel;
import com.nicico.internal.sales.goods.model.GoodsModel;
import com.nicico.internal.sales.goods.service.GoodBucketService;
import com.nicico.internal.sales.goods.special.repository.PreciousMetalRepository;
import com.nicico.internal.sales.goods.special.service.OfferTextProcess;
import com.nicico.internal.sales.ime.trade.IMETradeModel;
import com.nicico.internal.sales.proforma.dto.CashDepositCreateRequest;
import com.nicico.internal.sales.proforma.dto.CashSaleCreateRequest;
import com.nicico.internal.sales.proforma.dto.CashSaleDetailGenerator;
import com.nicico.internal.sales.proforma.dto.ProformaModelResponse;
import com.nicico.internal.sales.proforma.enums.*;
import com.nicico.internal.sales.proforma.model.ProformaDetailModel;
import com.nicico.internal.sales.proforma.model.ProformaGoodItemModel;
import com.nicico.internal.sales.proforma.model.ProformaMasterModel;
import com.nicico.internal.sales.proforma.repository.ProformaDetailRepository;
import com.nicico.internal.sales.proforma.repository.ProformaGoodItemRepository;
import com.nicico.internal.sales.proforma.repository.ProformaMasterRepository;
import com.nicico.internal.sales.proforma.service.ProformaContractService;
import com.nicico.internal.sales.proforma.service.ProformaModelHelper;
import com.nicico.internal.sales.proforma.service.ProformaSerialService;
import com.nicico.internal.sales.proforma.service.ProformaValidationService;
import com.nicico.internal.sales.salecondition.model.SaleConditionModel;
import com.nicico.internal.sales.trade.model.TradeExtractModel;
import com.nicico.internal.sales.trade.repository.TradeExtractRepository;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.nicico.internal.sales.proforma.service.ProformaModelHelper.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class CashSaleServiceImpl implements CashSaleService {

	private static final String MSG_TRADE_NOT_FOUND = "آگهی عرضه وجود ندارد";
	private static final String MSG_PROFORMA_VALIDATION_ERROR = "خطا در داده های پیش فاکتور:";
	private static final String MSG_USER_NO_ACCESS = "شما دسترسی لازم برای این عملیات را ندارید";
	private static final String MSG_BROKER_NOT_FOUND = "اطلاعات کارگزار وجود ندارد";
	private static final String DEFAULT_PLACEHOLDER = "-";

	private final CustomerRepository customerRepository;
	private final GoodBucketService goodBucketService;
	private final ProformaSerialService proformaSerialService;
	private final ProformaValidationService proformaValidationService;
	private final OfferTextProcess offerTextProcess;
	private final ProformaMasterRepository proformaMasterRepository;
	private final ProformaDetailRepository proformaDetailRepository;
	private final ProformaGoodItemRepository proformaGoodItemRepository;
	private final ProformaProcessService proformaProcessService;
	private final ProformaContractService proformaContractService;
	private final TradeExtractRepository tradeExtractRepository;
	private final BrokerRepository brokerRepository;
	private final PreciousMetalRepository preciousMetalRepository;
	private final ProcessVariableProvider processVariableProvider;

	// ==================== PUBLIC SERVICE METHODS ====================

	@Override
	@Transactional(rollbackFor = Exception.class)
	public String create(CashSaleCreateRequest requestDto) {
		log.debug("Creating cash sale proforma for tradeId: {}", requestDto.getTradeId());

		proformaValidationService.validateCashSaleData(requestDto);

		if (!proformaProcessService.canStartProcess()) {
			throw new InternalSaleCustomException.ValidationException(MSG_USER_NO_ACCESS);
		}

		boolean isPrecious = isPreciousMetal(requestDto.getTradeId());
		ProformaMasterModel model = isPrecious
				? createPreciousProformaMaster(requestDto)
				: createRegularProformaMaster(requestDto);

		startProformaProcess(model);
		proformaMasterRepository.saveAndFlush(model);

		log.info("Cash sale proforma created successfully with contractNo: {}", model.getContractNo());
		return model.getContractNo().toString();
	}

	// ==================== PURE DETAIL GENERATION ====================

	@Override
	@Transactional(readOnly = true)
	public List<ProformaDetailModel> generatePureDetail(CashDepositCreateRequest requestDto) {
		log.debug("Generating pure cash deposit detail for tradeId: {}", requestDto.getTradeId());

		TradeExtractModel tradeExtract = findTradeExtract(requestDto.getTradeId());
		CashSaleDetailGenerator params = buildPureDetailGenerator(requestDto, tradeExtract);

		List<ProformaGoodItemModel> goodItems = isPreciousMetal(requestDto.getTradeId())
				? List.of(generatePurePreciousGoodItem(params))
				: List.of(generatePureRegularGoodItem(params));

		DetailTotals detailTotals = calculateDetailTotals(goodItems);
		String performaNo = proformaSerialService.getProformaSerial(1).get(0);
		ProformaDetailModel detailModel = buildDetailModel(params, performaNo, detailTotals);
		detailModel.setDeadlineDays(params.saleConditionModel().getShippingDeadline());
		applyDepositAmounts(detailModel, requestDto);
		attachGoodItems(detailModel, goodItems);

		return List.of(detailModel);
	}

	private ProformaGoodItemModel generatePureRegularGoodItem(CashSaleDetailGenerator params) {
		TradeExtractModel tradeExtract = params.tradeExtract();
		String description = offerTextProcess.findDescriptionByPaymentCode(tradeExtract.getPaymentCode());
		String lot = offerTextProcess.extractLotNumber(description);
		String cleanName = processGoodName(params.good(), description);
		double quantity = resolveWeight(params).doubleValue();
		CashGoodItemCalculation calc = calculateCashGoodItem(
				params.tradeModel(), params.goodsBucketModel(), params.vat(), quantity,
				params.cashPercentTotal(), params.good().getId(), cleanName, lot);
		return buildGoodItemModel(calc);
	}

	private ProformaGoodItemModel generatePurePreciousGoodItem(CashSaleDetailGenerator params) {
		TradeExtractModel tradeExtract = params.tradeExtract();
		double netWeight = resolveWeight(params).doubleValue();
		PreciousGoodItemCalculation calc = calculatePreciousGoodItem(
				params.tradeModel(), params.goodsBucketModel(), params.vat(), netWeight,
				netWeight, params.cashPercentTotal(), params.good().getId(),
				params.good().getDescription(), null);
		String finalGoodName = buildPreciousGoodName(params.good(), tradeExtract);
		return buildPreciousGoodItemModel(calc, finalGoodName, extractLotNumber(tradeExtract));
	}

	/**
	 * مبلغ ردیف پیش فاکتور فیش واریزی: مبلغ کل بدون مالیات، مبلغ نهایی بر اساس نوع فیش
	 * (با مالیات / بدون مالیات) و مبلغ مالیات اختلاف این دو مبلغ است.
	 * اگر مبالغ فیش در درخواست نیامده باشد، مقادیر محاسبه شده از اقلام کالا حفظ می شود.
	 */
	private void applyDepositAmounts(ProformaDetailModel detailModel, CashDepositCreateRequest requestDto) {
		detailModel.setProformaIssueType(ProformaIssueType.CASH_DEPOSIT_RECEIPT);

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

	private CashSaleDetailGenerator buildPureDetailGenerator(CashDepositCreateRequest requestDto, TradeExtractModel tradeExtract) {
		int jalaliYear = Integer.parseInt(tradeExtract.getContractDate().substring(0, 4));
		IMETradeModel tradeModel = proformaContractService.getTradeModel(tradeExtract.getPaymentCode());
		GoodsModel goodsModel = proformaContractService.getGoodsModel(tradeExtract.getPaymentCode());
		SaleConditionModel saleConditionModel = proformaContractService.getSaleConditionModel(tradeExtract.getPaymentCode());
		GoodsBucketModel goodsBucketModel = goodBucketService.findByPaymentCodeModel(tradeExtract.getPaymentCode());
		CustomerModel customerModel = getCustomerModel(tradeExtract.getPaymentCode());

		return new CashSaleDetailGenerator(
				toPureDetailRequest(requestDto), tradeModel, proformaContractService.getVat(jalaliYear),
				goodsModel, jalaliYear, customerModel, goodsBucketModel,
				saleConditionModel, tradeExtract, true);
	}

	/**
	 * تبدیل درخواست فیش واریزی به درخواست فروش نقدی معادل؛ فیش واریزی یک ردیف با وزن خالص
	 * درخواست و به صورت تمام نقدی (بدون سهم اعتباری) است.
	 */
	private CashSaleCreateRequest toPureDetailRequest(CashDepositCreateRequest requestDto) {
		CashSaleCreateRequest request = new CashSaleCreateRequest();
		request.setContractNo(requestDto.getContractNo());
		request.setTradeId(requestDto.getTradeId());
		request.setOrderDate(requestDto.getOrderDate());
		request.setProformaIssueType(ProformaIssueType.CASH_DEPOSIT_RECEIPT);
		request.setCashPercentTotal(true);
		request.setNetWeight(requestDto.getNetWeight());
		request.setTotalWeight(requestDto.getNetWeight());
		return request;
	}

	/**
	 * وزن/مقدار فروش: وزن خالص درخواست، در غیر این صورت وزن کل درخواست و در نهایت مقدار قرارداد.
	 */
	private BigDecimal resolveWeight(CashSaleDetailGenerator params) {
		if (params.requestDto().getNetWeight() != null) {
			return params.requestDto().getNetWeight();
		}
		if (params.requestDto().getTotalWeight() != null) {
			return params.requestDto().getTotalWeight();
		}
		if (params.tradeExtract().getUnitCount() != null) {
			return BigDecimal.valueOf(params.tradeExtract().getUnitCount());
		}
		return BigDecimal.ZERO;
	}

	// ==================== PROFORMA MASTER CREATION ====================
	private ProformaMasterModel createRegularProformaMaster(CashSaleCreateRequest requestDto) {
		log.debug("Creating regular proforma master");
		ProformaModelResponse contractDetail = getRegularContractDetail(requestDto);
		return saveProformaWithDetails(contractDetail);
	}

	private ProformaMasterModel createPreciousProformaMaster(CashSaleCreateRequest requestDto) {
		log.debug("Creating precious proforma master");
		ProformaModelResponse contractDetail = getPreciousContractDetail(requestDto);
		return saveProformaWithDetails(contractDetail);
	}

	private ProformaMasterModel saveProformaWithDetails(ProformaModelResponse contractDetail) {
		ProformaMasterModel master = contractDetail.getMasterModel();
		List<ProformaDetailModel> details = distinctDetails(contractDetail.getDetailModels());
		syncMasterGoodNameFromDetails(master, details);

		ProformaMasterModel savedMaster = proformaMasterRepository.saveAndFlush(master);
		saveDetailsAndGoodItems(savedMaster, details);
		savedMaster.setProformaDetailModelLists(details);
		proformaMasterRepository.flush();
		return savedMaster;
	}

	private void saveDetailsAndGoodItems(ProformaMasterModel master, List<ProformaDetailModel> details) {
		for (ProformaDetailModel detail : details) {
			List<ProformaGoodItemModel> goodItems = new ArrayList<>(detail.getProformaGoodItemModels());
			detail.setProformaMasterModel(master);
			detail.setProformaMasterId(master.getId());
			ProformaDetailModel savedDetail = proformaDetailRepository.save(detail);

			goodItems.forEach(item -> {
				item.setProformaDetailModel(savedDetail);
				item.setProformaDetailId(savedDetail.getId());
			});
			proformaGoodItemRepository.saveAll(goodItems);
		}
	}

	// ==================== CONTRACT DETAIL METHODS ====================

	private ProformaModelResponse getRegularContractDetail(CashSaleCreateRequest requestDto) {
		TradeExtractModel tradeExtract = findTradeExtract(requestDto.getTradeId());
		validateRequest(requestDto, tradeExtract);
		CashSaleDetailGenerator params = buildDetailGenerator(requestDto, tradeExtract);
		List<ProformaDetailModel> detailDtoList = generateRegularPerformaDetailList(params);
		Totals totals = calculateTotals(detailDtoList);
		CashCreditPercentages percentages = calculateCashCreditPercentages(params.goodsBucketModel(), requestDto.isCashPercentTotal());
		ProformaMasterModel masterModel = buildRegularMasterModel(tradeExtract, params, totals, percentages);
		setupFullRelationships(masterModel, detailDtoList);

		return ProformaModelResponse.builder()
				.masterModel(masterModel)
				.detailModels(detailDtoList)
				.build();
	}

	private ProformaModelResponse getPreciousContractDetail(CashSaleCreateRequest requestDto) {
		TradeExtractModel tradeExtract = findTradeExtract(requestDto.getTradeId());
		validateRequest(requestDto, tradeExtract);
		CashSaleDetailGenerator params = buildDetailGenerator(requestDto, tradeExtract);
		List<ProformaDetailModel> detailDtoList = generatePreciousPerformaDetailList(params);
		Totals totals = calculateTotals(detailDtoList);
		CashCreditPercentages percentages = calculateCashCreditPercentages(params.goodsBucketModel(), requestDto.isCashPercentTotal());
		ProformaMasterModel masterModel = buildPreciousMasterModel(tradeExtract, params, totals, percentages);
		setupFullRelationships(masterModel, detailDtoList);

		return ProformaModelResponse.builder()
				.masterModel(masterModel)
				.detailModels(detailDtoList)
				.build();
	}

	// ==================== DETAIL GENERATION ====================

	private List<ProformaDetailModel> generateRegularPerformaDetailList(CashSaleDetailGenerator params) {
		CashSaleCreateRequest requestDto = params.requestDto();
		List<String> proformaSerial = proformaSerialService.getProformaSerial(requestDto.getParts().size());

		return IntStream.range(0, requestDto.getParts().size())
				.mapToObj(i -> {
					List<ProformaGoodItemModel> goodItem = generateRegularGoodItem(params, i);
					DetailTotals detailTotals = calculateDetailTotals(goodItem);
					ProformaDetailModel detailModel = buildDetailModel(params, proformaSerial.get(i), detailTotals);
					attachGoodItems(detailModel, goodItem);
					return detailModel;
				})
				.collect(Collectors.toCollection(LinkedHashSet::new))
				.stream()
				.toList();
	}

	private List<ProformaDetailModel> generatePreciousPerformaDetailList(CashSaleDetailGenerator params) {
		List<String> proformaSerial = proformaSerialService.getProformaSerial(1);
		ProformaGoodItemModel goodItem = generatePreciousGoodItem(params);
		List<ProformaGoodItemModel> goodItems = List.of(goodItem);
		DetailTotals detailTotals = calculateDetailTotals(goodItems);
		ProformaDetailModel detailModel = buildDetailModel(params, proformaSerial.get(0), detailTotals);
		attachGoodItems(detailModel, goodItems);
		return List.of(detailModel);
	}

	private void attachGoodItems(ProformaDetailModel detailModel, List<ProformaGoodItemModel> goodItems) {
		goodItems.forEach(item -> item.setProformaDetailModel(detailModel));
		detailModel.getProformaGoodItemModels().addAll(goodItems);
	}

	private ProformaDetailModel buildDetailModel(CashSaleDetailGenerator params, String performaNo, DetailTotals detailTotals) {
		return ProformaDetailModel.builder()
				.proformaGoodItemModels(new ArrayList<>())
				.jalaaliYear(params.jalaliYear())
				.storageDeadline(params.saleConditionModel().getStorageDeadline())
				.storageCost(params.saleConditionModel().getStorageCost())
				.creditExpirePeriod(params.saleConditionModel().getCreditExpirePeriod())
				.shippingDeadline(params.saleConditionModel().getShippingDeadline())
				.paymentDeferral(params.saleConditionModel().getPaymentDeferral())
				.deadlineDays(params.requestDto().getDeadlineDays())
				.saleConditionId(params.saleConditionModel().getId())
				.goodsBucketId(params.goodsBucketModel().getId())
				.performaNo(performaNo)
				.performaDate(new Date())
				.totalAmount(detailTotals.totalAmount())
				.finalPrice(detailTotals.finalAmount())
				.vatAmount(detailTotals.vatAmount())
				.saleType(SaleType.EXWORKS)
				.settlementType(SettlementType.CASH.name())
				.proformaIssueType(ProformaIssueType.FROM_CREDIT_FACILITIES)
				.orderDate(params.requestDto().getOrderDate())
				.contractDate(params.tradeModel().getContractDate())
				.proformaReversalStatus(ProformaReversalStatus.NORMAL)
				.extraBillOfPercent(BigDecimal.ZERO)
				.extraBillOfExchangeAmount(BigDecimal.ZERO)
				.disputedDaysFee(BigDecimal.ZERO)
				.build();
	}

	// ==================== GOOD ITEM GENERATION ====================
	private List<ProformaGoodItemModel> generateRegularGoodItem(CashSaleDetailGenerator params, int rank) {
		TradeExtractModel tradeExtract = findTradeExtract(params.requestDto().getTradeId());
		String description = offerTextProcess.findDescriptionByPaymentCode(tradeExtract.getPaymentCode());
		String lot = offerTextProcess.extractLotNumber(description);
		String cleanName = processGoodName(params.good(), description);
		double quantity = params.requestDto().getParts().get(rank).doubleValue();
		CashGoodItemCalculation calc = calculateCashGoodItem(
				params.tradeModel(), params.goodsBucketModel(), params.vat(), quantity,
				params.requestDto().isCashPercentTotal(), params.good().getId(), cleanName, lot);
		return List.of(buildGoodItemModel(calc));
	}

	private ProformaGoodItemModel generatePreciousGoodItem(CashSaleDetailGenerator params) {
		TradeExtractModel tradeExtract = params.tradeExtract();
		double netWeight = params.requestDto().getNetWeight().doubleValue();
		double totalWeight = params.requestDto().getTotalWeight().doubleValue();
		PreciousGoodItemCalculation calc = calculatePreciousGoodItem(
				params.tradeModel(), params.goodsBucketModel(), params.vat(), netWeight,
				totalWeight, params.requestDto().isCashPercentTotal(), params.good().getId(),
				params.good().getDescription(), null);
		proformaValidationService.validateNetWeight(calc);
		String finalGoodName = buildPreciousGoodName(params.good(), tradeExtract);
		String lot = extractLotNumber(tradeExtract);
		return buildPreciousGoodItemModel(calc, finalGoodName, lot);
	}

	private ProformaGoodItemModel buildGoodItemModel(CashGoodItemCalculation calc) {
		return ProformaGoodItemModel.builder()
				.goodId(calc.goodId())
				.goodName(calc.goodName())
				.unitId(calc.unitId())
				.vatPercent(calc.vatPercent())
				.quantity(calc.quantity())
				.creditQuantity(calc.creditQuantity())
				.unitPriceCredit(calc.unitPriceCredit())
				.unitPriceCash(calc.unitPriceCash())
				.unitPrice(calc.unitPrice())
				.creditAmount(calc.creditAmount())
				.cashAmount(calc.cashAmount())
				.vatCashAmount(calc.vatCashAmount())
				.vatCreditAmount(calc.vatCreditAmount())
				.vatAmount(calc.vatAmount())
				.interestPercent(calc.interestPercent())
				.totalAmount(calc.totalAmount())
				.finalAmount(calc.finalAmount())
				.netQuantity(calc.netQuantity())
				.lotNumber(calc.lotNumber())
				.creditPercentage(calc.creditPercentage())
				.build();
	}

	private ProformaGoodItemModel buildPreciousGoodItemModel(PreciousGoodItemCalculation calc, String goodName, String lot) {

		return ProformaGoodItemModel.builder()
				.goodId(calc.goodId())
				.goodName(goodName)
				.unitId(calc.unitId())
				.lotNumber(lot)
				.quantity(calc.quantity())
				.creditQuantity(calc.creditQuantity())
				.unitPriceCredit(calc.unitPriceCredit())
				.unitPriceCash(calc.unitPriceCash())
				.unitPrice(calc.unitPrice())
				.creditAmount(calc.creditAmount())
				.cashAmount(calc.cashAmount())
				.vatCashAmount(calc.vatCashAmount())
				.vatCreditAmount(calc.vatCreditAmount())
				.vatAmount(calc.vatAmount())
				.vatPercent(calc.vatPercent())
				.interestPercent(calc.interestPercent())
				.totalAmount(calc.totalAmount())
				.finalAmount(calc.finalAmount())
				.creditPercentage(calc.creditPercentage())
				.netQuantity(calc.netQuantity())
				.build();
	}

	// ==================== MASTER MODEL BUILDERS ====================

	private ProformaMasterModel buildRegularMasterModel(TradeExtractModel tradeExtract, CashSaleDetailGenerator params, Totals totals, CashCreditPercentages percentages) {
		CustomerModel customerModel = params.customerModel();
		IMETradeModel tradeModel = params.tradeModel();

		return ProformaMasterModel.builder()
				.deadlineDays(params.requestDto().getDeadlineDays())
				.commissionPercentage(0.0)
				.cashPercentage(percentages.cashPercentage())
				.creditPercentage(percentages.creditPercentage())
				.contractNo(Long.valueOf(tradeExtract.getContractNo()))
				.paymentCode(tradeExtract.getPaymentCode())
				.processId(DEFAULT_PLACEHOLDER)
				.reversalProcessId(DEFAULT_PLACEHOLDER)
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
				.proformaIssueType(ProformaIssueType.FROM_CREDIT_FACILITIES)
				.goodId(params.good().getId())
				.goodName(params.good().getName())
				.isProcessFinal(false)
				.isReversalProcessFinal(false)
				.contractDate(params.tradeModel().getContractDate())
				.tradeId(params.requestDto().getTradeId())
				.settlementType(SettlementType.CASH.name())
				.brokerId(Long.valueOf(tradeModel.getSellerBrokerCode()))
				.brokerName(tradeModel.getSellerBrokerPersianName())
				.brokerNationalCode(DEFAULT_PLACEHOLDER)
				.imeCommoditySymbol(tradeModel.getCommoditySymbol())
				.offerDescription(tradeModel.getOfferDescription())
				.depositSlipWithTax(BigDecimal.ZERO)
				.depositSlipWithoutTax(BigDecimal.ZERO)
				.depositSlipType(null)
				.build();
	}

	private ProformaMasterModel buildPreciousMasterModel(TradeExtractModel tradeExtract, CashSaleDetailGenerator params, Totals totals, CashCreditPercentages percentages) {
		CustomerModel customerModel = params.customerModel();
		IMETradeModel tradeModel = params.tradeModel();

		return ProformaMasterModel.builder()
				.contractNo(Long.valueOf(tradeExtract.getContractNo()))
				.paymentCode(tradeExtract.getPaymentCode())
				.processId(DEFAULT_PLACEHOLDER)
				.reversalProcessId(DEFAULT_PLACEHOLDER)
				.cashPercentage(percentages.cashPercentage())
				.commissionPercentage(0.0)
				.deadlineDays(params.requestDto().getDeadlineDays())
				.creditPercentage(percentages.creditPercentage())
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
				.proformaIssueType(ProformaIssueType.FROM_CREDIT_FACILITIES)
				.goodId(params.good().getId())
				.goodName(params.good().getDescription())
				.contractDate(params.tradeModel().getContractDate())
				.tradeId(params.requestDto().getTradeId())
				.isProcessFinal(false)
				.isReversalProcessFinal(false)
				.brokerId(Long.valueOf(tradeModel.getSellerBrokerCode()))
				.brokerName(tradeModel.getSellerBrokerPersianName())
				.brokerNationalCode(DEFAULT_PLACEHOLDER)
				.imeCommoditySymbol(tradeModel.getCommoditySymbol())
				.offerDescription(tradeModel.getOfferDescription())
				.settlementType(SettlementType.CASH.name())
				.build();
	}

	// ==================== HELPER METHODS ====================

	private CashSaleDetailGenerator buildDetailGenerator(CashSaleCreateRequest requestDto, TradeExtractModel tradeExtract) {
		int jalaliYear = DateUtility.getJalaliYear(requestDto.getOrderDate());
		IMETradeModel tradeModel = proformaContractService.getTradeModel(tradeExtract.getPaymentCode());
		GoodsModel goodsModel = proformaContractService.getGoodsModel(tradeExtract.getPaymentCode());
		SaleConditionModel saleConditionModel = proformaContractService.getSaleConditionModel(tradeExtract.getPaymentCode());
		GoodsBucketModel goodsBucketModel = goodBucketService.findByPaymentCodeModel(tradeExtract.getPaymentCode());
		CustomerModel customerModel = getCustomerModel(tradeExtract.getPaymentCode());

		return new CashSaleDetailGenerator(
				requestDto, tradeModel, proformaContractService.getVat(jalaliYear),
				goodsModel, jalaliYear, customerModel, goodsBucketModel,
				saleConditionModel, tradeExtract, requestDto.isCashPercentTotal());
	}

	private void validateRequest(CashSaleCreateRequest requestDto, TradeExtractModel tradeExtract) {
		proformaValidationService.validateDate(requestDto);
		proformaValidationService.validateProformaData(requestDto);
		proformaValidationService.validateCashSaleData(requestDto);
	}

	private void startProformaProcess(ProformaMasterModel masterModel) {
		ProformaVariablesInput input = processVariableProvider.buildProformaVariablesInput(masterModel);
		var process = proformaProcessService.startProformaProcess(input);
		masterModel.setProcessId(process.getId());
		masterModel.setWorkflowApproveStatus(WorkflowApproveStatus.IN_PROGRESS);
	}

	private String buildPreciousGoodName(GoodsModel good, TradeExtractModel tradeExtract) {
		String cleanName = ProformaModelHelper.getCleanName(good);
		String rawDescription = offerTextProcess.findDescriptionByPaymentCode(tradeExtract.getPaymentCode());
		String selenium = offerTextProcess.hasSelenium(rawDescription);
		return cleanName + " " + selenium;
	}

	private String extractLotNumber(TradeExtractModel tradeExtract) {
		String rawDescription = offerTextProcess.findDescriptionByPaymentCode(tradeExtract.getPaymentCode());
		String lot = offerTextProcess.extractLotNumber(rawDescription);
		return lot != null ? lot : DEFAULT_PLACEHOLDER;
	}

	private boolean isPreciousMetal(Long tradeId) {
		try {
			TradeExtractModel tradeExtract = findTradeExtract(tradeId);
			return preciousMetalRepository.findByImeCommoditySymbol(tradeExtract.getCommoditySymbol()).isPresent();
		} catch (Exception e) {
			log.warn("Error checking precious metal for tradeId: {}", tradeId, e);
			return false;
		}
	}

	private TradeExtractModel findTradeExtract(Long tradeId) {
		return tradeExtractRepository.findById(tradeId)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(MSG_TRADE_NOT_FOUND));
	}

	// ==================== PUBLIC SERVICE METHODS ====================
	public CustomerModel getCustomerModel(String paymentCode) {
		List<String> err = new ArrayList<>();
		return customerRepository.findByNationalCode(
						proformaContractService.getTradeModel(paymentCode).getBuyerNationalCode())
				.orElseThrow(() -> new InternalSaleCustomException.ValidationException(MSG_PROFORMA_VALIDATION_ERROR, err));
	}


}