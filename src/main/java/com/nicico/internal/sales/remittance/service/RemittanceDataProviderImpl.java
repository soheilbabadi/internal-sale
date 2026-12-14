package com.nicico.internal.sales.remittance.service;

import com.nicico.copper.core.SecurityUtil;
import com.nicico.internal.sales.customer.model.CustomerModel;
import com.nicico.internal.sales.customer.repository.CustomerRepository;
import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.extrabill.model.ExtraBankBillModel;
import com.nicico.internal.sales.extrabill.repository.ExtraBillRepository;
import com.nicico.internal.sales.gaam.model.GaamModel;
import com.nicico.internal.sales.gaam.repository.GaamRepository;
import com.nicico.internal.sales.goods.model.GoodsBucketModel;
import com.nicico.internal.sales.goods.model.GoodsModel;
import com.nicico.internal.sales.goods.repository.GoodsRepository;
import com.nicico.internal.sales.goods.service.GoodBucketService;
import com.nicico.internal.sales.goods.service.GoodsService;
import com.nicico.internal.sales.goods.special.repository.OfferTextRepository;
import com.nicico.internal.sales.goods.special.service.OfferTextProcess;
import com.nicico.internal.sales.ime.trade.IMETradeModel;
import com.nicico.internal.sales.ime.trade.IMETradeRepository;
import com.nicico.internal.sales.lc.model.LcModel;
import com.nicico.internal.sales.lc.repository.LcRepository;
import com.nicico.internal.sales.loading.model.IssuePlaceModel;
import com.nicico.internal.sales.loading.model.LoadingPlaceModel;
import com.nicico.internal.sales.loading.repository.IssuePlaceRepository;
import com.nicico.internal.sales.loading.repository.LoadingPlaceRepository;
import com.nicico.internal.sales.proforma.enums.ProformaIssueType;
import com.nicico.internal.sales.proforma.enums.WorkflowApproveStatus;
import com.nicico.internal.sales.proforma.model.ProformaDetailModel;
import com.nicico.internal.sales.proforma.model.ProformaGoodItemModel;
import com.nicico.internal.sales.proforma.model.ProformaMasterModel;
import com.nicico.internal.sales.proforma.repository.ProformaMasterRepository;
import com.nicico.internal.sales.remittance.dto.RemittanceCreateDto;
import com.nicico.internal.sales.remittance.enums.IssueSourceType;
import com.nicico.internal.sales.remittance.enums.RemittanceSourceType;
import com.nicico.internal.sales.remittance.model.*;
import com.nicico.internal.sales.remittance.repository.RemittanceProformaDataProviderRepository;
import com.nicico.internal.sales.remittance.repository.RemittanceSulfuricAcidDataProviderRepository;
import com.nicico.internal.sales.remittance.repository.RemittanceTradeDataProviderRepository;
import com.nicico.internal.sales.remittance.repository.SettlementExtractRepository;
import com.nicico.internal.sales.salecondition.repository.SaleConditionRepository;
import com.nicico.internal.sales.salecondition.service.SaleConditionService;
import com.nicico.internal.sales.util.date.DateUtility;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class RemittanceDataProviderImpl implements RemittanceDataProvider {
	private static final String DEFAULT_PLACEHOLDER = "-";
	private static final long DEFAULT_UNIT_ID = 0L;
	private static final int VALIDITY_PERIOD_DAYS = 21;
	private static final Date DEFAULT_DATE = new Date(0);
	private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
	private static final BigDecimal ZERO = BigDecimal.ZERO;

	private static final String ERROR_PROFORMA_NOT_FOUND = "پیش فاکتور وجود ندارد";
	private static final String ERROR_LC_NOT_FOUND = "اعتبار اسنادی وجود ندارد";
	private static final String ERROR_GOOD_NOT_FOUND = "کالا وجود ندارد";
	private static final String ERROR_CUSTOMER_NOT_FOUND = "مشتری مورد نظر وجود ندارد";
	private static final String ERROR_LOADING_PLACE_NOT_FOUND = "محل بارگیری مورد نظر وجود ندارد";
	private static final String ERROR_TRADE_NOT_FOUND = "کالای مورد نظر وجود ندارد";
	private static final String ERROR_ISSUE_PLACE_NOT_FOUND = "پرفورما مورد نظر وجود ندارد";
	private static final String ERROR_PROFORMA_DETAIL_NOT_FOUND = "جزئیات پیش فاکتور وجود ندارد";
	private static final String ERROR_GAAM_NOT_FOUND = "اوراق گام وجود ندارد";
	private static final String ERROR_EXTRA_BILL_NOT_FOUND = "برات صادره وجود ندارد";
	private static final String ERROR_SETTLEMENT_DATE_NOT_FOUND = "تاریخ تسویه معامله وجود ندارد";
	private static final String ERROR_DELIVERY_DATE_NOT_FOUND = "تاریخ تحویل معامله وجود ندارد";
	private static final String ERROR_OFFER_TEXT_NOT_FOUND = "متن آگهی عرضه برای این کد پرداخت وجود ندارد";
	private static final String MSG_PAYMENT_CODE_NOT_FOUND = "کد پرداخت وجود ندارد";

	private final RemittanceTradeDataProviderRepository remittanceTradeDataProviderRepository;
	private final RemittanceProformaDataProviderRepository remittanceProformaDataProviderRepository;
	private final RemittanceSulfuricAcidDataProviderRepository remittanceSulfuricAcidDataProviderRepository;
	private final CustomerRepository customerRepository;
	private final LoadingPlaceRepository loadingPlaceRepository;
	private final IssuePlaceRepository issuePlaceRepository;
	private final LcRepository lcRepository;
	private final GaamRepository gaamRepository;
	private final ExtraBillRepository extraBillRepository;
	private final OfferTextProcess offerTextProcess;
	private final GoodsService goodsService;
	private final GoodBucketService goodBucketService;
	private final RemittanceTaxService taxService;
	private final ProformaMasterRepository proformaMasterRepository;
	private final IMETradeRepository imeTradeRepository;
	private final OfferTextRepository offerTextRepository;
	private final SettlementExtractRepository settlementExtractRepository;
	private final SaleConditionRepository saleConditionRepository;
	private final SaleConditionService saleConditionService;

	private final GoodsRepository goodsRepository;


	@Override
	public RemittanceMasterModel getRemittanceFromProforma(RemittanceCreateDto request) {
		RemittanceProformaDataProviderModel proformaData = remittanceProformaDataProviderRepository.findFirstByIdOrderByIdDesc(request.getTradeId())
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(ERROR_PROFORMA_NOT_FOUND));

		if (request.getNetWeight() == null) request.setNetWeight(proformaData.getTotalQuantity().doubleValue());

		ProformaMasterModel proformaMaster = proformaMasterRepository.findById(proformaData.getProformaMasterId())
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(ERROR_PROFORMA_NOT_FOUND));


		ProformaDetailModel proformaDetail = proformaMaster.getProformaDetailModelLists().stream()
				.filter(detail -> detail.getId() == request.getTradeId())
				.findFirst()
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(ERROR_PROFORMA_DETAIL_NOT_FOUND));
		ProformaGoodItemModel goodItem = extractFirstGoodItem(proformaDetail);
		RemittanceMasterModel masterModel = buildBaseMasterModel(request, proformaData.getPaymentCode(), proformaData.getContractDate(), proformaData.getTradeId());
		masterModel.setValidityDate(request.getValidityDate());
		BeanUtils.copyProperties(proformaData, masterModel);

		BigDecimal quantity = masterModel.getTotalQuantity();
		BigDecimal creditQuantity = goodItem.getCreditQuantity() != null ? goodItem.getCreditQuantity() : ZERO;
		GoodsBucketModel goodBucket = goodBucketService.findByPaymentCodeModel(proformaData.getPaymentCode());

		ProformaIssueType proformaIssueType = proformaData.getProformaIssueType();
		switch (proformaIssueType) {
			case LETTER_OF_CREDIT_OPENING:
				masterModel.setIssueSourceType(IssueSourceType.LETTER_OF_CREDIT_OPENING);
				break;
			case BANK_GUARANTEE:
				masterModel.setIssueSourceType(IssueSourceType.BANK_GUARANTEE);
				break;

			case CASH:
				masterModel.setIssueSourceType(IssueSourceType.CASH);
				break;
			case CASH_DEPOSIT_RECEIPT:
				masterModel.setIssueSourceType(IssueSourceType.CASH_DEPOSIT_RECEIPT);
				break;
			case FROM_CREDIT_FACILITIES:
				masterModel.setIssueSourceType(IssueSourceType.FROM_CREDIT_FACILITIES);
				break;
			case GAM_BONDS:
				masterModel.setIssueSourceType(IssueSourceType.GAM_BONDS);
				break;
			case EXTRA_BILL_OF_EXCHANGE:
				masterModel.setIssueSourceType(IssueSourceType.EXTRA_BILL_OF_EXCHANGE);
				break;
			default:
				masterModel.setIssueSourceType(IssueSourceType.UNKNOWN);
				break;
		}
		populateIssueDocumentData(masterModel, proformaData, proformaIssueType);
		masterModel.setGoodName(processGoodName(masterModel.getTradeId()));
		masterModel.setTradeId(proformaMaster.getTradeId());
		masterModel.setCustomerId(proformaMaster.getCustomerId());
		masterModel.setCustomerName(proformaMaster.getCustomerName());
		masterModel.setEconomicCode(proformaMaster.getEconomicCode());
		masterModel.setNationalCode(proformaMaster.getNationalCode());
		masterModel.setPaymentCode(proformaMaster.getPaymentCode());
		masterModel.setPackingId(goodBucket.getPackingId());
		masterModel.setPackingName(goodBucket.getPackingName());
		masterModel.setProcessFinal(false);
		masterModel.setProformaMasterId(proformaMaster.getId());
		masterModel.setProformaDetailId(proformaData.getProformaDetailId());
		masterModel.setProformaNo(proformaData.getProformaNo());
		masterModel.setProformaDate(proformaData.getProformaDate());
		masterModel.setContractNo(String.valueOf(proformaMaster.getContractNo()));
		masterModel.setIsDelayPenalty(proformaData.getIsDelayPenalty());
		masterModel.setSellerBrokerName(proformaData.getSellerBrokerName());
		masterModel.setBuyerBrokerName(proformaData.getBuyerBrokerName());
		masterModel.setTradingBankId(proformaData.getTradingBankId());
		masterModel.setTradingBankTitle(proformaData.getTradingBankName());
		masterModel.setTradingBankBranchTitle(proformaData.getTradingBankBranchName());
		masterModel.setSettlementType(proformaData.getSettlementType());
		masterModel.setSettlementTypeDesc(proformaData.getSettlementTypeDesc());
		masterModel.setRemittanceUnitPriceCredit(proformaData.getCreditUnitPrice());
		masterModel.setRemittanceQuantity(quantity);
		masterModel.setRemittanceQuantityCash(quantity.subtract(creditQuantity));
		masterModel.setRemittanceQuantityCredit(creditQuantity);
		masterModel.setRemittanceUnitPriceCash(BigDecimal.valueOf(proformaData.getUnitPrice()));
		masterModel.setCashPercentage(proformaData.getCashPercentage());
		masterModel.setCreditPercentage(proformaData.getCreditPercentage());
		masterModel.setBrokerId(proformaMaster.getBrokerId());
		masterModel.setBrokerName(proformaMaster.getBrokerName());
		masterModel.setBrokerNationalCode("-");
		masterModel.setTotalQuantity(proformaMaster.getTotalQuantity());
		masterModel.setTotalFinalAmount(proformaMaster.getTotalFinalAmount());
		masterModel.setOfferDescription(proformaMaster.getOfferDescription());
		masterModel.setImeCommoditySymbol(proformaMaster.getImeCommoditySymbol());
		masterModel.setLotNumber(proformaData.getLotNumber());
		GoodItemInput goodItemInput = new GoodItemInput(
				proformaData.getGoodId(),
				masterModel.getGoodName(),
				Double.valueOf(proformaData.getUnitCount()),
				proformaData.getUnitPrice(),
				proformaData.getCashAmount(),
				proformaData.getFinalAmount(),
				proformaData.getPaymentCode()
		);
		RemittanceGoodItemModel goodItemModel = createGoodItem(request, goodItemInput);
		return createRemittanceWithGoodItem(masterModel, goodItemModel);
	}

	@Override
	public RemittanceMasterModel getRemittanceFromTrade(RemittanceCreateDto request) {
		RemittanceTradeDataProviderModel trade = getTradeById(request);
		CustomerModel customer = customerRepository.findById(trade.getCustomerId())
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(ERROR_CUSTOMER_NOT_FOUND));
		GoodsBucketModel goodBucket = goodBucketService.getOnSpecificDateModel(trade.getGoodId(), DateUtility.toGregorianDate(trade.getContractDate()));
		RemittanceMasterModel masterModel = buildBaseMasterModel(request, trade.getPaymentCode(), trade.getContractDate(), request.getTradeId());
		masterModel.setValidityDate(request.getValidityDate());
		BeanUtils.copyProperties(trade, masterModel);

		BigDecimal quantity = BigDecimal.valueOf(trade.getUnitCount());
		BigDecimal cashQuantity = BigDecimal.valueOf(trade.getUnitCount());
		BigDecimal totalQuantity = BigDecimal.valueOf(trade.getUnitCount());

		if (request.getNetWeight() != null && request.getNetWeight() != 0) {
			quantity = BigDecimal.valueOf(request.getNetWeight());
			cashQuantity = BigDecimal.valueOf(request.getNetWeight());
			totalQuantity = BigDecimal.valueOf(request.getNetWeight());
		}


		double unitPriceCredit = trade.getUnitPrice();
		String offerText = offerTextRepository.getDescriptionByPaymentCode(trade.getPaymentCode());
		if (offerText == null) {
			throw new InternalSaleCustomException.ResourceNotFoundException(ERROR_OFFER_TEXT_NOT_FOUND);
		}

		masterModel.setTradeId(trade.getId());
		masterModel.setRemittanceUnitPriceCredit(BigDecimal.valueOf(unitPriceCredit));
		masterModel.setCustomerId(customer.getId());
		masterModel.setCustomerName(customer.getName());
		masterModel.setEconomicCode(customer.getEconomicCode());
		masterModel.setNationalCode(customer.getNationalCode());
		masterModel.setPaymentCode(trade.getPaymentCode());
		masterModel.setPackingId(goodBucket.getPackingId());
		masterModel.setPackingName(goodBucket.getPackingName());
		masterModel.setGoodId(goodBucket.getGoodId());
		masterModel.setGoodName(processGoodName(request.getTradeId()));
		masterModel.setProcessFinal(false);
		masterModel.setIssueSourceType(IssueSourceType.CASH);
		masterModel.setProformaMasterId(DEFAULT_UNIT_ID);
		masterModel.setProformaDetailId(DEFAULT_UNIT_ID);
		masterModel.setLcId(DEFAULT_UNIT_ID);
		masterModel.setLcNo(DEFAULT_PLACEHOLDER);
		masterModel.setProformaNo(DEFAULT_PLACEHOLDER);
		masterModel.setProformaDate(DEFAULT_DATE);
		masterModel.setProformaIssueType(ProformaIssueType.CASH);
		masterModel.setLcExpiryDate(DEFAULT_DATE);
		masterModel.setSettlementDueDate(DEFAULT_DATE);
		masterModel.setIssuerBankId(DEFAULT_UNIT_ID);
		masterModel.setIssuerBankName(DEFAULT_PLACEHOLDER);
		masterModel.setIssuerBankBranchCode(DEFAULT_PLACEHOLDER);
		masterModel.setIssuerBankBranchName(DEFAULT_PLACEHOLDER);
		masterModel.setTradingBankId(0L);
		masterModel.setTradingBankTitle(DEFAULT_PLACEHOLDER);
		masterModel.setTradingBankBranchTitle(DEFAULT_PLACEHOLDER);
		masterModel.setRemittanceQuantity(quantity);
		masterModel.setRemittanceQuantityCash(cashQuantity);
		masterModel.setRemittanceQuantityCredit(BigDecimal.ZERO);
		masterModel.setRemittanceUnitPriceCash(BigDecimal.valueOf(trade.getUnitPrice()));
		masterModel.setCashPercentage(HUNDRED);
		masterModel.setCreditPercentage(BigDecimal.ZERO);
		masterModel.setProcessFinal(false);
		masterModel.setBrokerId(trade.getSellerBrokerId());
		masterModel.setBrokerName(trade.getBuyerBrokerName());
		masterModel.setBrokerNationalCode("-");
		masterModel.setTotalQuantity(totalQuantity);
		masterModel.setTotalFinalAmount(BigDecimal.valueOf(trade.getUnitPrice() * trade.getUnitCount()));
		masterModel.setOfferDescription(trade.getOfferDescription());
		masterModel.setImeCommoditySymbol(trade.getImeCommoditySymbol());


		GoodItemInput goodItemInput = new GoodItemInput(
				trade.getGoodId(),
				masterModel.getGoodName(),
				Double.valueOf(trade.getUnitCount()),
				trade.getUnitPrice(),
				trade.getCashAmount(),
				trade.getFinalAmount(),
				trade.getPaymentCode()
		);
		RemittanceGoodItemModel goodItemModel = createGoodItem(request, goodItemInput);

		return createRemittanceWithGoodItem(masterModel, goodItemModel);
	}

	@Override
	public RemittanceMasterModel getRemittanceFromSulfuricAcid(RemittanceCreateDto request) {
		RemittanceSulfuricAcidDataProviderModel trade = getTradeSulfuricAcidById(request);
		CustomerModel customer = customerRepository.findById(trade.getCustomerId())
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(ERROR_CUSTOMER_NOT_FOUND));

		GoodsBucketModel goodBucket = goodBucketService.getOnSpecificDateModel(trade.getGoodId(), new Date());


		RemittanceMasterModel masterModel = buildBaseMasterModel(request, trade.getContractDate(), goodBucket, request.getTradeId());
		masterModel.setValidityDate(request.getValidityDate());
		BeanUtils.copyProperties(trade, masterModel);
		BigDecimal quantity = BigDecimal.valueOf(trade.getUnitCount());
		BigDecimal cashQuantity = BigDecimal.valueOf(trade.getUnitCount());
		double unitPriceCredit = trade.getUnitPrice();


		masterModel.setTradeId(trade.getId());
		masterModel.setRemittanceUnitPriceCredit(BigDecimal.valueOf(unitPriceCredit));
		masterModel.setCustomerId(customer.getId());
		masterModel.setCustomerName(customer.getName());
		masterModel.setEconomicCode(customer.getEconomicCode());
		masterModel.setNationalCode(customer.getNationalCode());
		masterModel.setPaymentCode(trade.getPaymentCode());
		masterModel.setPackingId(goodBucket.getPackingId());
		masterModel.setPackingName(goodBucket.getPackingName());
		masterModel.setGoodId(goodBucket.getGoodId());
		masterModel.setProcessFinal(false);
		masterModel.setIssueSourceType(IssueSourceType.CASH);
		masterModel.setProformaMasterId(DEFAULT_UNIT_ID);
		masterModel.setProformaDetailId(DEFAULT_UNIT_ID);
		masterModel.setLcId(DEFAULT_UNIT_ID);
		masterModel.setLcNo(DEFAULT_PLACEHOLDER);
		masterModel.setProformaNo(DEFAULT_PLACEHOLDER);
		masterModel.setProformaDate(DEFAULT_DATE);
		masterModel.setProformaIssueType(ProformaIssueType.CASH);
		masterModel.setLcExpiryDate(DEFAULT_DATE);
		masterModel.setSettlementDueDate(DEFAULT_DATE);
		masterModel.setIssuerBankId(DEFAULT_UNIT_ID);
		masterModel.setIssuerBankName(DEFAULT_PLACEHOLDER);
		masterModel.setIssuerBankBranchCode(DEFAULT_PLACEHOLDER);
		masterModel.setIssuerBankBranchName(DEFAULT_PLACEHOLDER);
		masterModel.setTradingBankId(0L);
		masterModel.setTradingBankTitle(DEFAULT_PLACEHOLDER);
		masterModel.setTradingBankBranchTitle(DEFAULT_PLACEHOLDER);
		masterModel.setRemittanceQuantity(quantity);
		masterModel.setRemittanceQuantityCash(cashQuantity);
		masterModel.setRemittanceQuantityCredit(BigDecimal.ZERO);
		masterModel.setRemittanceUnitPriceCash(BigDecimal.valueOf(trade.getUnitPrice()));
		masterModel.setCashPercentage(HUNDRED);
		masterModel.setCreditPercentage(BigDecimal.ZERO);
		masterModel.setProcessFinal(false);
		masterModel.setBrokerId(trade.getSellerBrokerId());
		masterModel.setBrokerName(trade.getBuyerBrokerName());
		masterModel.setBrokerNationalCode("-");
		masterModel.setTotalQuantity(BigDecimal.valueOf(trade.getUnitCount()));
		masterModel.setTotalFinalAmount(BigDecimal.valueOf(trade.getUnitPrice() * trade.getUnitCount()));
		masterModel.setOfferDescription(trade.getOfferDescription());
		masterModel.setImeCommoditySymbol(trade.getImeCommoditySymbol());
		masterModel.setLotNumber(offerTextProcess.extractLotNumber(trade.getOfferDescription()));
		GoodItemInput goodItemInput = new GoodItemInput(
				trade.getGoodId(),
				masterModel.getGoodName(),
				Double.valueOf(trade.getUnitCount()),
				trade.getUnitPrice(),
				trade.getCashAmount(),
				trade.getFinalAmount(),
				trade.getPaymentCode()
		);
		RemittanceGoodItemModel goodItemModel = createGoodItem(request, goodItemInput);
		return createRemittanceWithGoodItem(masterModel, goodItemModel);
	}

	@Override
	public String getLotNumber(Long tradeId, RemittanceSourceType sourceType) {
		try {
			if (sourceType == RemittanceSourceType.TRADE) {
				IMETradeModel trade = imeTradeRepository.findFirstByIdOrderByContractDateDesc(tradeId)
						.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(ERROR_TRADE_NOT_FOUND));
				return extractLotNumber(trade.getOfferDescription());
			} else if (sourceType == RemittanceSourceType.PROFORMA) {
				RemittanceProformaDataProviderModel proformaData = remittanceProformaDataProviderRepository.findFirstByIdOrderByIdDesc(tradeId)
						.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(ERROR_PROFORMA_NOT_FOUND));
				return extractLotNumber(proformaData.getOfferDescription());
			}
			if (sourceType == RemittanceSourceType.SULFURIC_ACID) return "-";
		} catch (Exception e) {
			log.error(e.getMessage());
			return "-";
		}
		return "-";
	}

	@Override
	public String getLotNumber(Long tradeId) {

		IMETradeModel trade = imeTradeRepository.findFirstByIdOrderByContractDateDesc(tradeId)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(ERROR_TRADE_NOT_FOUND));
		return extractLotNumber(trade.getOfferDescription());

	}


	private RemittanceMasterModel createRemittanceWithGoodItem(RemittanceMasterModel masterModel,
	                                                           RemittanceGoodItemModel goodItemModel) {
		goodItemModel.setRemittanceMasterModel(masterModel);
		masterModel.setRemittanceGoodItemModels(List.of(goodItemModel));
		return masterModel;
	}

	private RemittanceMasterModel buildBaseMasterModel(RemittanceCreateDto request,
	                                                   String paymentCode, String contractDate, Long tradeId) {
		IssuePlaceModel issuePlace = issuePlaceRepository.findById(request.getIssuePlaceId())
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(ERROR_ISSUE_PLACE_NOT_FOUND));
		LoadingPlaceModel loadingPlace = loadingPlaceRepository.findById(request.getLoadingPortId())
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(ERROR_LOADING_PLACE_NOT_FOUND));
		String lotNumber = extractLotNumber(paymentCode);
		GoodsBucketModel goodBucket = goodBucketService.findByPaymentCodeModel(paymentCode);
		var trade = imeTradeRepository.findFirstByPaymentCodeOrderByIdDesc(paymentCode)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(
						MSG_PAYMENT_CODE_NOT_FOUND));
		RemittanceMasterModel masterModel = new RemittanceMasterModel();
		masterModel.setRemittanceDate(new Date());
		masterModel.setLotNumber(lotNumber);
		masterModel.setContractDate(DateUtility.toGregorianDate(contractDate));
		masterModel.setContractDateJalali(contractDate);
		masterModel.setLoadingPort(loadingPlace.getPlaceTitle());
		masterModel.setLoadingPortId(loadingPlace.getId());
		masterModel.setIssuePlaceId(issuePlace.getId());
		masterModel.setIssuePlace(issuePlace.getPlaceTitle());
		masterModel.setProcessId(DEFAULT_PLACEHOLDER);
		masterModel.setWorkflowApproveStatus(WorkflowApproveStatus.DRAFT);
		masterModel.setIssuerId(SecurityUtil.getUserId());
		masterModel.setIssuerName(SecurityUtil.getFirstName() + " " + SecurityUtil.getLastName());
		masterModel.setProcessFinal(false);
		masterModel.setRemittanceNumber(DEFAULT_PLACEHOLDER);
		masterModel.setTargetAddress(DEFAULT_PLACEHOLDER);
		masterModel.setDescription(DEFAULT_PLACEHOLDER);
		masterModel.setPackingId(goodBucket.getPackingId());
		masterModel.setPackingName(goodBucket.getPackingName());
		masterModel.setTaxAmount(BigDecimal.valueOf(taxService.calculateTax(request)));
		masterModel.setGoodId(goodBucket.getGoodId());
		masterModel.setGoodName(processGoodName(tradeId));


		return masterModel;
	}


	private RemittanceMasterModel buildBaseMasterModel(RemittanceCreateDto request,
	                                                   String contractDate, GoodsBucketModel goodBucket, Long tradeId) {
		IssuePlaceModel issuePlace = issuePlaceRepository.findById(request.getIssuePlaceId())
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(ERROR_ISSUE_PLACE_NOT_FOUND));
		LoadingPlaceModel loadingPlace = loadingPlaceRepository.findById(request.getLoadingPortId())
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(ERROR_LOADING_PLACE_NOT_FOUND));
		String lotNumber = getLotNumber(tradeId, request.getSourceType());
		RemittanceMasterModel masterModel = new RemittanceMasterModel();
		masterModel.setRemittanceDate(new Date());
		masterModel.setLotNumber(lotNumber);
		masterModel.setContractDate(DateUtility.toGregorianDate(contractDate));
		masterModel.setContractDateJalali(contractDate);
		masterModel.setLoadingPort(loadingPlace.getPlaceTitle());
		masterModel.setLoadingPortId(loadingPlace.getId());
		masterModel.setIssuePlaceId(issuePlace.getId());
		masterModel.setIssuePlace(issuePlace.getPlaceTitle());
		masterModel.setProcessId(DEFAULT_PLACEHOLDER);
		masterModel.setWorkflowApproveStatus(WorkflowApproveStatus.DRAFT);
		masterModel.setIssuerId(SecurityUtil.getUserId());
		masterModel.setIssuerName(SecurityUtil.getFirstName() + " " + SecurityUtil.getLastName());
		masterModel.setProcessFinal(false);
		masterModel.setRemittanceNumber(DEFAULT_PLACEHOLDER);
		masterModel.setTargetAddress(DEFAULT_PLACEHOLDER);
		masterModel.setDescription(DEFAULT_PLACEHOLDER);
		masterModel.setPackingId(goodBucket.getPackingId());
		masterModel.setPackingName(goodBucket.getPackingName());
		masterModel.setTaxAmount(BigDecimal.valueOf(taxService.calculateTax(request)));
		masterModel.setGoodId(goodBucket.getGoodId());
		masterModel.setGoodName(processGoodName(tradeId));

		return masterModel;
	}


	private RemittanceGoodItemModel createGoodItem(RemittanceCreateDto request, GoodItemInput input) {
		if (goodsService.isPreciousMetal(input.goodId)) {
			return createPreciousMetalGoodItem(request, input.goodId, input.goodName, input.unitCount,
					input.unitPrice, input.paymentCode);
		}
		return createStandardGoodItem(input);
	}

	private RemittanceGoodItemModel createStandardGoodItem(GoodItemInput input) {

		String lot = extractLotNumber(input.paymentCode);
		BigDecimal price = BigDecimal.valueOf(input.unitPrice);
		BigDecimal quantity = BigDecimal.valueOf(input.unitCount);
		RemittanceGoodItemModel goodItemModel = new RemittanceGoodItemModel();
		goodItemModel.setGoodId(input.goodId);
		goodItemModel.setGoodName(input.goodName);
		goodItemModel.setUnitId(DEFAULT_UNIT_ID);
		goodItemModel.setQuantity(quantity);
		goodItemModel.setCreditQuantity(ZERO);
		goodItemModel.setUnitPrice(price);
		goodItemModel.setUnitPriceCash(price);
		goodItemModel.setUnitPriceCredit(price);
		goodItemModel.setCashAmount(price.multiply(quantity));
		goodItemModel.setCreditAmount(ZERO);
		goodItemModel.setTotalAmount(input.cashAmount);
		goodItemModel.setVatAmount(ZERO);
		goodItemModel.setNetQuantity(quantity);
		goodItemModel.setFinalAmount(input.finalAmount);
		goodItemModel.setLotNumber(lot);
		goodItemModel.setCreditPercentage(ZERO);

		return goodItemModel;
	}

	private RemittanceGoodItemModel createPreciousMetalGoodItem(RemittanceCreateDto request, Long goodId, String goodName,
	                                                            Double unitCount, Double unitPrice,
	                                                            String paymentCode) {

		long calculatedCashAmount = Math.round(unitCount * unitPrice);
		String lot = extractLotNumber(paymentCode);
		BigDecimal calculatedAmount = BigDecimal.valueOf(calculatedCashAmount);

		RemittanceGoodItemModel goodItemModel = new RemittanceGoodItemModel();
		goodItemModel.setGoodId(goodId);
		goodItemModel.setGoodName(goodName);
		goodItemModel.setUnitId(DEFAULT_UNIT_ID);
		goodItemModel.setQuantity(BigDecimal.valueOf(unitCount));
		goodItemModel.setCreditQuantity(ZERO);
		goodItemModel.setUnitPrice(BigDecimal.valueOf(unitPrice));
		goodItemModel.setUnitPriceCash(BigDecimal.valueOf(unitPrice));
		goodItemModel.setUnitPriceCredit(ZERO);
		goodItemModel.setCashAmount(calculatedAmount);
		goodItemModel.setCreditAmount(ZERO);
		goodItemModel.setTotalAmount(calculatedAmount);
		goodItemModel.setNetQuantity(BigDecimal.valueOf(request.getNetWeight()));
		goodItemModel.setFinalAmount(calculatedAmount);
		goodItemModel.setLotNumber(lot);
		goodItemModel.setCreditPercentage(ZERO);

		return goodItemModel;
	}

	@Override
	public String extractLotNumber(String paymentCode) {
		return offerTextProcess.extractLotNumber(
				offerTextProcess.findDescriptionByPaymentCode(paymentCode));
	}

	private void populateIssueDocumentData(RemittanceMasterModel masterModel,
	                                       RemittanceProformaDataProviderModel proformaData,
	                                       ProformaIssueType proformaIssueType) {
		if (proformaIssueType == ProformaIssueType.LETTER_OF_CREDIT_OPENING) {
			LcModel lc = findRemittanceLc(masterModel, proformaData);
			masterModel.setLcId(lc.getId());
			masterModel.setLcNo(lc.getLcNo());
			masterModel.setIssuerBankId(lc.getIssuerBankId());
			masterModel.setIssuerBankName(lc.getIssuerBankName());
			masterModel.setIssuerBankBranchName(lc.getIssuerBankBranchName());
			masterModel.setIssuerBankBranchCode(lc.getIssuerBankBranchCode());
			masterModel.setLcExpiryDate(lc.getLcExpiryDate());
			masterModel.setSettlementDueDate(lc.getSettlementDueDate());
		} else if (proformaIssueType == ProformaIssueType.GAM_BONDS) {
			GaamModel gaam = findRemittanceGaam(masterModel);
			masterModel.setLcNo(gaam.getSepamCode());
			masterModel.setLcId(gaam.getId());
			masterModel.setIssuerBankId(gaam.getIssuerBankId());
			masterModel.setIssuerBankName(gaam.getIssuerBankName());
			masterModel.setIssuerBankBranchName(gaam.getBranchName());
			masterModel.setIssuerBankBranchCode(gaam.getBranchCode());
			masterModel.setLcExpiryDate(gaam.getDueDate());
			masterModel.setSettlementDueDate(gaam.getDueDate());
		} else if (proformaIssueType == ProformaIssueType.EXTRA_BILL_OF_EXCHANGE) {
			ExtraBankBillModel extraBill = findRemittanceExtraBill(masterModel);
			masterModel.setLcNo(extraBill.getSepamCode());
			masterModel.setLcId(extraBill.getId());
			masterModel.setIssuerBankId(extraBill.getIssuerBankId());
			masterModel.setIssuerBankName(extraBill.getIssuerBankName());
			masterModel.setIssuerBankBranchName(extraBill.getBranchName());
			masterModel.setIssuerBankBranchCode(extraBill.getBranchCode());
			masterModel.setLcExpiryDate(extraBill.getDueDate());
			masterModel.setSettlementDueDate(extraBill.getDueDate());
		} else {
			masterModel.setLcId(DEFAULT_UNIT_ID);
			masterModel.setLcNo(DEFAULT_PLACEHOLDER);
			masterModel.setIssuerBankId(DEFAULT_UNIT_ID);
			masterModel.setIssuerBankName(DEFAULT_PLACEHOLDER);
			masterModel.setIssuerBankBranchName(DEFAULT_PLACEHOLDER);
			masterModel.setIssuerBankBranchCode(DEFAULT_PLACEHOLDER);
			masterModel.setLcExpiryDate(DEFAULT_DATE);
			masterModel.setSettlementDueDate(DEFAULT_DATE);
		}
	}

	private LcModel findRemittanceLc(RemittanceMasterModel masterModel, RemittanceProformaDataProviderModel proformaData) {
		if (masterModel.getLcId() != null) {
			return lcRepository.findById(masterModel.getLcId())
					.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(ERROR_LC_NOT_FOUND));
		}
		return lcRepository.findByProformaNo(proformaData.getProformaNo())
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(ERROR_LC_NOT_FOUND));
	}

	private GaamModel findRemittanceGaam(RemittanceMasterModel masterModel) {
		return gaamRepository.findByMasterId(masterModel.getProformaMasterId())
				.stream()
				.findFirst()
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(ERROR_GAAM_NOT_FOUND));
	}

	private ExtraBankBillModel findRemittanceExtraBill(RemittanceMasterModel masterModel) {
		return extraBillRepository.findByMasterId(masterModel.getProformaMasterId())
				.stream()
				.findFirst()
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(ERROR_EXTRA_BILL_NOT_FOUND));
	}

	private ProformaGoodItemModel extractFirstGoodItem(ProformaDetailModel proformaDetail) {
		var items = proformaDetail.getProformaGoodItemModels();
		if (items == null || items.isEmpty()) {
			throw new InternalSaleCustomException.ResourceNotFoundException(ERROR_GOOD_NOT_FOUND);
		}
		return items.get(0);
	}

	private RemittanceTradeDataProviderModel getTradeById(RemittanceCreateDto request) {
		return remittanceTradeDataProviderRepository.findFirstByIdOrderByContractDateDesc(request.getTradeId())
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(ERROR_TRADE_NOT_FOUND));
	}


	private RemittanceSulfuricAcidDataProviderModel getTradeSulfuricAcidById(RemittanceCreateDto request) {
		return remittanceSulfuricAcidDataProviderRepository.findFirstByIdOrderByContractDateDesc(request.getTradeId())
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(ERROR_TRADE_NOT_FOUND));
	}

	@Override
	public Date lastDeliveryDeadline(RemittanceCreateDto request) {
		try {
			var dataProviderModel = imeTradeRepository.findFirstByIdOrderByContractDateDesc(request.getTradeId())
					.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(ERROR_TRADE_NOT_FOUND));
			var deadline = imeTradeRepository.findMaxDateByContractNoAndContractDetailNo(dataProviderModel.getContractNo(), dataProviderModel.getContractDetailNo())
					.orElse(DateUtility.getJalaliDate(new Date()));

			var saleCondition = saleConditionService.getCommoditySymbolOnSpecificDateModel(dataProviderModel.getCommoditySymbol(), DateUtility.toGregorianDate(dataProviderModel.getContractDate()));
			return DateUtility.toDate(DateUtility.toLocalDate(DateUtility.toGregorianDate(deadline)).plusDays(saleCondition.getShippingDeadline()));
		} catch (Exception exception) {
			log.error(exception.getMessage());
		}
		return DateUtility.toDate(DateUtility.toLocalDate(new Date()).plusDays(30));

	}


//
//	private Date calculateValidityDate(RemittanceCreateDto request, boolean isProforma) {
//		return isProforma ? lastDeliveryDeadlineProforma(request) : lastDeliveryDeadlineTrade(request);
//	}
//
//	private Date calculateDeadline(Date settlement, Date delivery) {
//		validateDates(settlement, delivery);
//		Date laterDate = settlement.after(delivery) ? settlement : delivery;
//		return addDays(laterDate);
//	}

	@Override
	public String processGoodName(Long tradeId) {
		String description = offerTextProcess.findDescriptionByTradId(tradeId);
		IMETradeModel imeTradeModel = imeTradeRepository.findFirstByIdOrderByIdDesc(tradeId).get();
		GoodsModel goodsModel = goodsRepository.findByImeCommoditySymbol(imeTradeModel.getCommoditySymbol()).get();
		String hasSelenium = offerTextProcess.hasSelenium(description);
		if (description.contains("سولفور مولیبدن سونگون")) {
			log.info("processGoodName - tradeId: {} returned: {}", tradeId, "سولفور مولیبدن سونگون");
			return "سولفور مولیبدن سونگون";
		}

		if (description.contains("سولفور مولیبدن سرچشمه")) {
			log.info("processGoodName - tradeId: {} returned: {}", tradeId, "سولفور مولیبدن سرچشمه");
			return "سولفور مولیبدن";
		}
		if (goodsModel.getName().contains("گران")) {
			log.info("processGoodName - tradeId: {} returned: {}", tradeId, "کنسانتره فلزات گرانبها " + hasSelenium);
			return "کنسانتره فلزات گرانبها " + hasSelenium;
		}
		log.info("processGoodName - tradeId: {} returned: {}", tradeId, goodsModel.getDescription());
		return goodsModel.getDescription();
	}

	private record GoodItemInput(Long goodId, String goodName, Double unitCount, Double unitPrice,
	                             BigDecimal cashAmount, BigDecimal finalAmount, String paymentCode) {
	}
}
