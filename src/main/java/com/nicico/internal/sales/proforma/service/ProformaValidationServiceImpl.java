package com.nicico.internal.sales.proforma.service;

import com.nicico.internal.sales.customer.model.CustomerModel;
import com.nicico.internal.sales.customer.repository.CustomerRepository;
import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.goods.model.GoodsBucketModel;
import com.nicico.internal.sales.goods.repository.GoodsRepository;
import com.nicico.internal.sales.goods.service.GoodBucketService;
import com.nicico.internal.sales.goods.service.GoodsService;
import com.nicico.internal.sales.goods.special.repository.PreciousMetalRepository;
import com.nicico.internal.sales.ime.trade.IMETradeModel;
import com.nicico.internal.sales.ime.trade.IMETradeRepository;
import com.nicico.internal.sales.lc.model.LcModel;
import com.nicico.internal.sales.lc.repository.LcRepository;
import com.nicico.internal.sales.pms.service.PMSCustomerService;
import com.nicico.internal.sales.proforma.dto.*;
import com.nicico.internal.sales.proforma.enums.ProformaIssueType;
import com.nicico.internal.sales.proforma.enums.WorkflowApproveStatus;
import com.nicico.internal.sales.proforma.model.ProformaMasterModel;
import com.nicico.internal.sales.proforma.repository.ProformaMasterRepository;
import com.nicico.internal.sales.reversal.dto.ProformaReversalCreateRequest;
import com.nicico.internal.sales.trade.model.TradeExtractStartProformaModel;
import com.nicico.internal.sales.trade.repository.TradeExtractStartProformaRepository;
import com.nicico.internal.sales.util.date.DateUtility;
import com.nicico.internal.sales.vat.repository.VatRepository;
import com.nicico.internal.sales.wf.service.ProcessVariableProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.text.MessageFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ProformaValidationServiceImpl implements ProformaValidationService {

	private static final String MSG_TRADE_NOT_FOUND = "آگهی عرضه وجود ندارد";
	private static final String MSG_PROFORMA_NOT_FOUND = "پیش فاکتور وجود ندارد";
	private static final String MSG_CUSTOMER_NOT_FOUND = "اطلاعات مشتری پیدا نشد";
	private static final String MSG_PAYMENT_CODE_NOT_FOUND = "کد پرداخت وجود ندارد";
	private static final String MSG_VAT_NOT_FOUND = "مالیات بر ارزش افزوده تعریف نشده است";
	private static final String MSG_INVALID_DATA = "اطلاعات پیش فاکتور نادرست است";
	private static final String MSG_WEIGHT_NOT_DEFINED = "وزن پیش فاکتور تعریف نشده است";
	private static final String MSG_ORDER_DATE_REQUIRED = "ورود تاریخ سفارش اجباری است";
	private static final String MSG_ISSUTYPE_NOT_DEFINED = "نوع پیش فاکتور صادره مشخص نشده است";
	private static final String MSG_ISSUTYPE_INVALID = "نوع پیش فاکتور صادره نامعتبر است. مقادیر مجاز: LETTER_OF_CREDIT_OPENING, CASH, CASH_DEPOSIT_RECEIPT, FROM_CREDIT_FACILITIES, GAM_BONDS, EXTRA_BILL_OF_EXCHANGE";
	private static final Set<ProformaIssueType> VALID_ISSUE_TYPES = EnumSet.of(
			ProformaIssueType.LETTER_OF_CREDIT_OPENING,
			ProformaIssueType.CASH,
			ProformaIssueType.CASH_DEPOSIT_RECEIPT,
			ProformaIssueType.FROM_CREDIT_FACILITIES,
			ProformaIssueType.GAM_BONDS,
			ProformaIssueType.EXTRA_BILL_OF_EXCHANGE
	);
	private static final String MSG_CONTRACT_EXISTS = "برای این شماره قرارداد قبلا پیش فاکتور صادر شده است";
	private static final String MSG_PRECIOUS_METAL_NOT_DEFINED = "{0} از نوع فلزات گرانبها تعریف نشده است";
	private static final String MSG_NET_WEIGHT_INVALID = "وزن خالص نادرست است";
	private static final String MSG_ORDER_DATE_RANGE = "تاریخ سفارش پیش فاکتور باید بعد از تاریخ قرارداد و حداکثر ۶ روز کاری پس از آن باشد";
	private static final String MSG_CONTRACT_NO_PROFORMA = "این شماره قرارداد فاقد پیش فاکتور است";
	private static final String MSG_REVERSAL_NOT_FINISHED = "فرایند ابطال پیش فاکتور قرارداد شماره {0} هنوز پایان نیافته است";
	private static final String MSG_CASH_SALE_WEIGHT_AND_PARTS = "در صورت تعریف وزن خشک، نمیتوان بیش از یک دیف پیش فاکتور ثبت کرد";
	private static final String MSG_CASH_SALE_ONLY_CREDIT = "فقط برای خرید نقدی از محل مطالبات امکان صدور پیش فاکتور وجود دارد";
	private static final String MSG_GOOD_BUCKET_NOT_DEFINED = "برای کالای {0} ضرایب پیش فاکتور تعریف نشده است. لطفا ضرایب پیش فاکتور را در قسمت اطلاعات پایه تکمیل کنید";
	private static final String MSG_ECONOMIC_CODE_REQUIRED = "اقتصاد کد (economicCode) مشتری الزامی است";
	private static final String MSG_REGISTER_NUMBER_REQUIRED = "شماره ثبت (registerNumber) مشتری الزامی است و باید برابر با اقتصاد کد باشد";
	private static final String MSG_PMS_GOOD_NOT_FOUND = "شناسه PMS برای نام کالا {0} یافت نشد";
	private static final String MSG_LC_EXISTS_NO_CANCEL = "برای این پیش فاکتور اعتبار اسنادی صادر شده است";
	private static final String MSG_CONTACT_ADDRESS_REQUIRED = "آدرس مشتری الزامی است";
	private static final String MSG_CONTACT_MOBILE_REQUIRED = "شماره موبایل مشتری الزامی است";
	private static final String MSG_CONTACT_PHONE_REQUIRED = "شماره تلفن مشتری الزامی است";
	private static final String MSG_CONTACT_EMAIL_REQUIRED = "ایمیل مشتری الزامی است";
	private static final String MSG_GENERAL_NO_REVERSAL = "امکان ابطال این پیش فاکتور وجود ندارد";
	private static final String MSG_PROFORMA_VALIDATION_ERROR = "خطا در داده های پیش فاکتور:";
	private static final String MSG_INVALID_CUSTOMER_DATA = "اطلاعات مشتری نادرست است";
	private static final String MSG_CUSTOMER_REGISTER_NUMBER_REQUIRED = "شماره ثبت (registerNumber) مشتری الزامی است";
	private static final String MSG_NET_WEIGHT_RANGE_INVALID = "مقدار وزن خالص خشک اشتباه است. وزن خالص خشک باید از مقدار نقدی بیشتر باشد";
	private static final String ERR_CREDIT_QUANTITY_MIN = "مقدار اعتباری باید حداقل 1 باشد";
	private static final String ERR_CREDIT_AMOUNT_MIN = "مبلغ اعتباری باید حداقل 1 باشد";
	private static final String ERR_VAT_AMOUNT_MIN = "مبلغ مالیات باید حداقل 1 باشد";
	private static final String ERR_CASH_EXCEEDS_NET = "مقدار نقدی نمی تواند از وزن خالص بیشتر باشد";

	private final IMETradeRepository imeTradeRepository;
	private final GoodsRepository goodsRepository;
	private final VatRepository taxVatRepository;
	private final CustomerRepository customerRepository;
	private final ProformaMasterRepository proformaMasterRepository;
	private final TradeExtractStartProformaRepository tradeExtractStartProformaRepository;
	private final PreciousMetalRepository preciousMetalRepository;
	private final LcRepository lcRepository;
	private final ProcessVariableProvider processVariableProvider;
	private final GoodBucketService goodBucketService;
	private final PMSCustomerService pMSCustomerService;
	private final GoodsService goodsService;


	private void repairMisesPms() {
//		pmExtraBillService.fixExtraBillWithoutPmsId();
//		pmsGaamService.fixGaamWithoutPmsId();
//		pmsLcService.fixLcWithoutPmsId();
//		pmsProformaService.fixProformaDetailWithoutPmsId();
//		remittanceService.fixRemittanceWithoutPmsId();
	}

	private boolean isValidIssueType(ProformaIssueType issueType) {
		return VALID_ISSUE_TYPES.contains(issueType);
	}

	@Override
	public List<String> validateProformaData(PerfomaCreateRequest requestDto) {

		repairMisesPms();

		var tradeExtract = requireTradeExtract(requestDto.getTradeId());

		List<String> errors = new ArrayList<>();
		if (requestDto.getProformaIssueType() == null) {
			errors.add(MSG_ISSUTYPE_NOT_DEFINED);
		} else if (!isValidIssueType(requestDto.getProformaIssueType())) {
			errors.add(MSG_ISSUTYPE_INVALID);
		}
		if (requestDto.getParts() == null || requestDto.getParts().isEmpty()) {
			errors.add(MSG_WEIGHT_NOT_DEFINED);
		}
		if (requestDto.getOrderDate() == null) {
			errors.add(MSG_ORDER_DATE_REQUIRED);
		}
		errors.addAll(validateCommonProformaData(tradeExtract.getPaymentCode()));
		if (isContractExists(Long.valueOf(tradeExtract.getContractNo()))) {
			errors.add(MSG_CONTRACT_EXISTS);
		}

		throwIfErrors(errors);
		return errors;
	}

	@Override
	public List<String> validateProformaData(BaseOrderRequest requestDto) {

		List<String> errors = new ArrayList<>();
		if (requestDto.getProformaIssueType() == null) {
			errors.add(MSG_ISSUTYPE_NOT_DEFINED);
		} else if (!isValidIssueType(requestDto.getProformaIssueType())) {
			errors.add(MSG_ISSUTYPE_INVALID);
		}
		if (requestDto.getOrderDate() == null) {
			errors.add(MSG_ORDER_DATE_REQUIRED);
		}
		var tradeExtract = requireTradeExtract(requestDto.getTradeId());
		errors.addAll(validateCommonProformaData(tradeExtract.getPaymentCode()));
		if (isContractExists(Long.valueOf(tradeExtract.getContractNo()))) {
			errors.add(MSG_CONTRACT_EXISTS);
		}

		throwIfErrors(errors);
		return errors;
	}

	@Override
	public List<String> validateProformaData(PreciousMetalProfomaCreateRequest requestDto) {

		repairMisesPms();

		var tradeExtract = requireTradeExtract(requestDto.getTradeId());
		List<String> errors = new ArrayList<>();
		if (requestDto.getProformaIssueType() == null) {
			errors.add(MSG_ISSUTYPE_NOT_DEFINED);
		} else if (!isValidIssueType(requestDto.getProformaIssueType())) {
			errors.add(MSG_ISSUTYPE_INVALID);
		}
		if (requestDto.getOrderDate() == null) {
			errors.add(MSG_ORDER_DATE_REQUIRED);
		}
		var goodModel = goodsRepository
				.findByImeCommodityId(Long.valueOf(getTradeModel(tradeExtract.getPaymentCode()).getCommodityCode()))
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(MSG_TRADE_NOT_FOUND));

		if (!preciousMetalRepository.existsById(goodModel.getId())) {
			errors.add(MessageFormat.format(MSG_PRECIOUS_METAL_NOT_DEFINED, goodModel.getDescription()));
		}
		errors.addAll(validateCommonProformaData(tradeExtract.getPaymentCode()));
		if (requestDto.getNetWeight() == null) {
			errors.add(MSG_NET_WEIGHT_INVALID);
		}
		if (isContractExists(Long.valueOf(tradeExtract.getContractNo()))) {
			errors.add(MSG_CONTRACT_EXISTS);
		}
		throwIfErrors(errors);
		return errors;
	}

	/**
	 * اعتبارسنجی صدور مجدد پیش فاکتور ابطال شده بر اساس درخواست ابطال.
	 * وجود مستر قرارداد و وضعیت ابطال ردیف های آن پیش از این در سرویس صدور مجدد بررسی شده است؛
	 * بنابراین بررسی تکراری قرارداد و جستجوی فلزات گرانبها از شناسه کالای تجارت در این متد انجام نمی شود.
	 */
	@Override
	public List<String> validateProformaData(ProformaReversalCreateRequest requestDto) {

		var tradeExtract = requireTradeExtract(requestDto.getTradeId());

		List<String> errors = new ArrayList<>();
		if (requestDto.getProformaIssueType() == null) {
			errors.add(MSG_ISSUTYPE_NOT_DEFINED);
		} else if (!isValidIssueType(requestDto.getProformaIssueType())) {
			errors.add(MSG_ISSUTYPE_INVALID);
		}
		if (requestDto.getOrderDate() == null) {
			errors.add(MSG_ORDER_DATE_REQUIRED);
		}
		errors.addAll(validateCommonProformaData(tradeExtract.getPaymentCode()));

		throwIfErrors(errors);
		return errors;
	}

	@Override
	public List<String> validateCashSaleData(CashSaleCreateRequest requestDto) {

		repairMisesPms();

		var tradeExtract = requireTradeExtract(requestDto.getTradeId());

		List<String> errors = new ArrayList<>();
		if (requestDto.getNetWeight() != null && !requestDto.getParts().isEmpty()) {
			errors.add(MSG_CASH_SALE_WEIGHT_AND_PARTS);
		}
		if (requestDto.getProformaIssueType() == null) {
			errors.add(MSG_ISSUTYPE_NOT_DEFINED);
		} else if (requestDto.getProformaIssueType() != ProformaIssueType.FROM_CREDIT_FACILITIES) {
			errors.add(MSG_CASH_SALE_ONLY_CREDIT);
		}
		if (requestDto.getOrderDate() == null) {
			errors.add(MSG_ORDER_DATE_REQUIRED);
		}
		errors.addAll(validateCommonProformaData(tradeExtract.getPaymentCode()));
		if (isContractExists(Long.valueOf(tradeExtract.getContractNo()))) {
			errors.add(MSG_CONTRACT_EXISTS);
		}
		throwIfErrors(errors);
		return errors;
	}

	@Override
	public List<String> validateCashDepositData(CashDepositCreateRequest requestDto) {
		repairMisesPms();

		var tradeExtract = requireTradeExtract(requestDto.getTradeId());

		List<String> errors = new ArrayList<>();

		errors.addAll(validateCommonProformaData(tradeExtract.getPaymentCode()));
		if (isContractExists(Long.valueOf(tradeExtract.getContractNo()))) {
			errors.add(MSG_CONTRACT_EXISTS);
		}

		tradeExtractStartProformaRepository.findFirstByPaymentCodeOrderByIdDesc(tradeExtract.getPaymentCode())
				.orElseThrow(() -> new InternalSaleCustomException.ValidationException(MSG_PAYMENT_CODE_NOT_FOUND));
		errors.addAll(validateVat());
		errors.addAll(validateGoodBucket(tradeExtract.getPaymentCode()));
		errors.addAll(validateCustomer(tradeExtract.getPaymentCode()));

		throwIfErrors(errors);
		return errors;
	}

	@Override
	public List<String> validateMixedProforma(MixedProformaRequest requestDto) {
		var tradeExtract = requireTradeExtract(requestDto.getTradeId());

		List<String> errors = new ArrayList<>();
		if (requestDto.getOrderDate() == null) {
			errors.add(MSG_ORDER_DATE_REQUIRED);
		}
		if (isContractExists(Long.valueOf(tradeExtract.getContractNo()))) {
			errors.add(MSG_CONTRACT_EXISTS);
		}
		if (requestDto.getOrderDate() != null) {
			LocalDate proformaDate = toLocalDate(requestDto.getOrderDate()).plusDays(1);
			LocalDate contractDate = toGregorianContractDate(tradeExtract.getPaymentCode());
			if (proformaDate.isBefore(contractDate) || proformaDate.isAfter(contractDate.plusDays(12))) {
				errors.add(MSG_ORDER_DATE_RANGE);
			}
		}
		throwIfErrors(errors);
		return errors;
	}

	@Override
	public List<String> validateReversal(Long masterId) {
		repairMisesPms();
		validateLcStatus(masterId);
		List<String> errors = new ArrayList<>();
		var proforma = proformaMasterRepository.findById(masterId);

		if (proforma.isEmpty()) {
			errors.add(MSG_CONTRACT_NO_PROFORMA);
			throw new InternalSaleCustomException.ValidationException(MSG_INVALID_DATA, errors);
		}
//		if (proforma.get().getIsProcessFinal() && ) {
//			throw new InternalSaleCustomException.ValidationException(MSG_GENERAL_NO_REVERSAL, errors);
//		}


		return errors;
	}

	@Override
	public boolean canStartReversal(Long masterId) {
		validateLcStatus(masterId);
		ProformaMasterModel proforma = proformaMasterRepository.findById(masterId)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(MSG_PROFORMA_NOT_FOUND));

		if (proforma.getWorkflowApproveStatus() == WorkflowApproveStatus.IN_PROGRESS) {
			throw new InternalSaleCustomException.ValidationException(MSG_REVERSAL_NOT_FINISHED);
		}
		return true;
	}

	@Override
	public void validateDate(PerfomaCreateRequest requestDto) {
		repairMisesPms();
		var tradeExtract = requireTradeExtract(requestDto.getTradeId());
		LocalDate proformaDate = toLocalDate(requestDto.getOrderDate()).plusDays(1);
		LocalDate contractDate = toGregorianContractDate(tradeExtract.getPaymentCode());
		if (proformaDate.isBefore(contractDate) || proformaDate.isAfter(contractDate.plusDays(12))) {
			throw new InternalSaleCustomException.ValidationException(MSG_ORDER_DATE_RANGE);
		}
	}

	@Override
	public void validateDate(CashSaleCreateRequest requestDto) {
		repairMisesPms();
		var tradeExtract = requireTradeExtract(requestDto.getTradeId());
		LocalDate proformaDate = toLocalDate(requestDto.getOrderDate()).plusDays(1);
		LocalDate contractDate = toGregorianContractDate(tradeExtract.getPaymentCode());
		if (proformaDate.isBefore(contractDate) || proformaDate.isAfter(contractDate.plusDays(12))) {
			throw new InternalSaleCustomException.ValidationException(MSG_ORDER_DATE_RANGE);
		}
	}

	public void validateLcStatus(Long masterId) {
		var lcList = lcRepository.findByMasterId(masterId);

		if (lcList.isEmpty()) {
			return;
		}

		for (LcModel lcModel : lcList) {
			if (lcModel.getWorkflowApproveStatus() == WorkflowApproveStatus.ACCEPTED || lcModel.getWorkflowApproveStatus() == WorkflowApproveStatus.IN_PROGRESS) {
				throw new InternalSaleCustomException.ValidationException(MSG_LC_EXISTS_NO_CANCEL);
			}
		}

	}

	public boolean isContractExists(Long contractNo) {
		List<WorkflowApproveStatus> statuses = List.of(WorkflowApproveStatus.DRAFT, WorkflowApproveStatus.IN_PROGRESS, WorkflowApproveStatus.ACCEPTED);
		return proformaMasterRepository.existsByContractNoAndWorkflowApproveStatusIn(contractNo, statuses);
	}

	private List<String> validateCommonProformaData(String paymentCode) {
		tradeExtractStartProformaRepository.findFirstByPaymentCodeOrderByIdDesc(paymentCode)
				.orElseThrow(() -> new InternalSaleCustomException.ValidationException(MSG_PAYMENT_CODE_NOT_FOUND));

		List<String> errors = new ArrayList<>();

		errors.addAll(validateVat());
		errors.addAll(validateGoodBucket(paymentCode));
		errors.addAll(validateCustomer(paymentCode));

		return errors;
	}

	private List<String> validateVat() {
		if (taxVatRepository.findByJalaliYear(DateUtility.getCurrentJalaliYear()).isEmpty()) {
			return List.of(MSG_VAT_NOT_FOUND);
		}
		return List.of();
	}

	private List<String> validateGoodBucket(String paymentCode) {
		List<String> errors = new ArrayList<>();

		var commodityCode = tradeExtractStartProformaRepository.findFirstByPaymentCodeOrderByIdDesc(paymentCode)
				.orElse(null);
		var goodOptional = goodsRepository.findByImeCommodityId(commodityCode.getCommodityCode());
		GoodsBucketModel goodBucket = goodBucketService.findByPaymentCodeModel(paymentCode);

		if ((goodBucket == null || goodBucket.getPackagingSize() == null) && goodOptional.isPresent()) {
			errors.add(MessageFormat.format(MSG_GOOD_BUCKET_NOT_DEFINED, goodOptional.get().getDescription()));
		}
		if (goodBucket != null) {
			errors.addAll(pmsGoodsValidation(goodBucket.getGoodName()));
		}

		return errors;
	}

	@Override
	public List<String> validateCustomer(String paymentCode) {
		var imeTradeOpt = imeTradeRepository.findFirstByPaymentCodeOrderByIdDesc(paymentCode);
		if (imeTradeOpt.isEmpty()) {
			return List.of(MSG_TRADE_NOT_FOUND);
		}

		var customerOpt = customerRepository.findByNationalCode(imeTradeOpt.get().getBuyerNationalCode());
		if (customerOpt.isEmpty()) {
			return List.of(MSG_CUSTOMER_NOT_FOUND);
		}

		List<String> errors = new ArrayList<>();
		CustomerModel customer = customerOpt.get();

		if (customer.getAddress() == null || customer.getAddress().isBlank()) {
			errors.add(MSG_CONTACT_ADDRESS_REQUIRED);
		}
		if (customer.getMobile() == null || customer.getMobile().isBlank()) {
			errors.add(MSG_CONTACT_MOBILE_REQUIRED);
		}
		if (customer.getEmail() == null || customer.getEmail().isBlank()) {
			errors.add(MSG_CONTACT_EMAIL_REQUIRED);
		}

		if (customer.getEconomicCode() == null || customer.getEconomicCode().isBlank()) {
			errors.add(MSG_ECONOMIC_CODE_REQUIRED);
			return errors;
		}
		if (customer.getRegisterNumber() == null || customer.getRegisterNumber().isBlank()) {
			errors.add(MSG_REGISTER_NUMBER_REQUIRED);
		}

		if (customer.getPhone() == null || customer.getPhone().isBlank()) {
			errors.add(MSG_CONTACT_PHONE_REQUIRED);
		}
		try {
			pMSCustomerService.findByEconomicCodeOrRegisterNumber(customer.getEconomicCode(), customer.getRegisterNumber());
			return List.of();
		} catch (InternalSaleCustomException e) {
			errors.add(e.getMessage());
		}

		return errors;
	}


	@Override
	public CustomerModel validateAndGetCustomer(String nationalCode) {
		List<String> errors = new ArrayList<>();
		CustomerModel customer = customerRepository.findByNationalCode(nationalCode)
				.orElseThrow(() -> {
					List<String> err = List.of(MSG_CUSTOMER_NOT_FOUND);
					return new InternalSaleCustomException.ValidationException(MSG_PROFORMA_VALIDATION_ERROR, err);
				});

		if (customer.getAddress() == null || customer.getAddress().isBlank()) {
			errors.add(MSG_CONTACT_ADDRESS_REQUIRED);
		}
		if (customer.getMobile() == null || customer.getMobile().isBlank()) {
			errors.add(MSG_CONTACT_MOBILE_REQUIRED);
		}
		if (customer.getEmail() == null || customer.getEmail().isBlank()) {
			errors.add(MSG_CONTACT_EMAIL_REQUIRED);
		}
		if (customer.getEconomicCode() == null || customer.getEconomicCode().isBlank()) {
			errors.add(MSG_ECONOMIC_CODE_REQUIRED);
		}
		if (customer.getRegisterNumber() == null || customer.getRegisterNumber().isBlank()) {
			errors.add(MSG_CUSTOMER_REGISTER_NUMBER_REQUIRED);
		}
		if (customer.getPhone() == null || customer.getPhone().isBlank()) {
			errors.add(MSG_CONTACT_PHONE_REQUIRED);
		}

		if (!errors.isEmpty()) {
			throw new InternalSaleCustomException.ValidationException(MSG_INVALID_CUSTOMER_DATA, errors);
		}

		return customer;
	}

	@Override
	public void validateNetWeight(ProformaModelHelper.PreciousGoodItemCalculation calc) {
		List<String> errors = new ArrayList<>();

		if (calc.creditQuantity().intValue() < 1) {
			errors.add(ERR_CREDIT_QUANTITY_MIN);
		}
		if (calc.creditAmount().intValue() < 1) {
			errors.add(ERR_CREDIT_AMOUNT_MIN);
		}
		if (calc.vatAmount().intValue() < 1) {
			errors.add(ERR_VAT_AMOUNT_MIN);
		}
		if (calc.cashQuantity().compareTo(calc.netQuantity()) > 0) {
			errors.add(ERR_CASH_EXCEEDS_NET);
		}

		if (!errors.isEmpty()) {
			throw new InternalSaleCustomException.ValidationException(
					MSG_NET_WEIGHT_RANGE_INVALID + ": " + String.join(", ", errors)
			);
		}
	}

	private List<String> pmsGoodsValidation(String goodsName) {
		Long pmsId = goodsService.findPmsIdByGoodName(goodsName);
		if (pmsId == null) {
			return List.of(MessageFormat.format(MSG_PMS_GOOD_NOT_FOUND, goodsName));
		}
		return List.of();
	}

	private TradeExtractStartProformaModel requireTradeExtract(Long tradeId) {
		return tradeExtractStartProformaRepository.findFirstByIdOrderByMasterIdDesc(tradeId)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(MSG_TRADE_NOT_FOUND));
	}

	private IMETradeModel getTradeModel(String paymentCode) {
		return imeTradeRepository.findFirstByPaymentCodeOrderByIdDesc(paymentCode)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(MSG_TRADE_NOT_FOUND));
	}

	private LocalDate toGregorianContractDate(String paymentCode) {
		return DateUtility.toGregorianDate(getTradeModel(paymentCode).getContractDate())
				.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
	}

	private LocalDate toLocalDate(java.util.Date date) {
		return date.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
	}

	private void throwIfErrors(List<String> errors) {
		if (!errors.isEmpty()) {
			throw new InternalSaleCustomException.ValidationException(MSG_INVALID_DATA, errors);
		}
	}
}
