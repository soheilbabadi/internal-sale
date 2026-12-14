package com.nicico.internal.sales.remittance.service;

import com.nicico.internal.sales.customer.model.CustomerModel;
import com.nicico.internal.sales.customer.repository.CustomerRepository;
import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.extrabill.repository.ExtraBillRepository;
import com.nicico.internal.sales.gaam.repository.GaamRepository;
import com.nicico.internal.sales.goods.service.GoodsService;
import com.nicico.internal.sales.goods.special.repository.PreciousMetalRepository;
import com.nicico.internal.sales.ime.trade.IMETradeModel;
import com.nicico.internal.sales.ime.trade.IMETradeRepository;
import com.nicico.internal.sales.lc.repository.LcRepository;
import com.nicico.internal.sales.loading.repository.LoadingPlaceRepository;
import com.nicico.internal.sales.pms.service.PMSCustomerService;
import com.nicico.internal.sales.proforma.enums.ProformaIssueType;
import com.nicico.internal.sales.proforma.enums.WorkflowApproveStatus;
import com.nicico.internal.sales.proforma.model.ProformaDetailModel;
import com.nicico.internal.sales.proforma.model.ProformaMasterModel;
import com.nicico.internal.sales.proforma.repository.ProformaDetailRepository;
import com.nicico.internal.sales.proforma.repository.ProformaMasterRepository;
import com.nicico.internal.sales.remittance.dto.RemittanceCreateDto;
import com.nicico.internal.sales.remittance.enums.RemittanceSourceType;
import com.nicico.internal.sales.remittance.model.RemittanceMasterModel;
import com.nicico.internal.sales.remittance.model.RemittanceSulfuricAcidDataProviderModel;
import com.nicico.internal.sales.remittance.repository.RemittanceMasterRepository;
import com.nicico.internal.sales.remittance.repository.RemittanceSulfuricAcidDataProviderRepository;
import com.nicico.internal.sales.wf.service.RemittanceProcessService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class RemittanceValidationImpl implements RemittanceValidation {
	private static final String INVALID_REMITTANCE_DATA_MESSAGE = "اطلاعات ثبت حواله نادرست است";
	private static final String INVALID_REMITTANCE_VALIDITY_DATE = "تاریخ اعتبار حواله پر نشده است";
	private static final String INVALID_REMITTANCE_CREDIT = "برای این نوع حواله باید اعتبار مربوطه ثبت شده باشد";
	private static final String MSG_SETTLEMENT_TYPE_UNKNOWN = "نوع تسویه هنوز در وضعیت نامشخص است";
	private static final String MSG_PROFORMA_NOT_APPROVED = "این پیش فاکتور هنوز تایید نشده است";
	private static final String MSG_TRADE_NOT_FOUND_BY_ID = "معامله با شناسه مورد نظر وجود ندارد";
	private static final String MSG_PROFORMA_NOT_FOUND_BY_ID = "پیش فاکتور با شناسه مورد نظر وجود ندارد";
	private static final String MSG_NET_WEIGHT_REQUIRED = "وزن خالص خشک برای کالاهای فلزات گرانبها الزامی است";
	private static final String MSG_LOADING_PLACE_INVALID = "محل بارگیری معتبر نیست";
	private static final String MSG_CUSTOMER_NOT_FOUND = "مشتری مورد نظر وجود ندارد";
	private static final String MSG_CUSTOMER_ECONOMIC_CODE_NOT_REGISTERED = "کد اقتصادی مشتری ثبت نشده است. لطفا ابتدا کد اقتصادی مشتری را در اطلاعات پایه تکمیل کنید";


	private static final String MSG_TRADE_NOT_FOUND = "آگهی عرضه وجود ندارد";
	private static final String MSG_PROFORMA_NOT_FOUND = "پیش فاکتور وجود ندارد";
	private static final String MSG_PAYMENT_CODE_NOT_FOUND = "کد پرداخت وجود ندارد";
	private static final String MSG_VAT_NOT_FOUND = "مالیات بر ارزش افزوده تعریف نشده است";
	private static final String MSG_INVALID_DATA = "اطلاعات پیش فاکتور نادرست است";
	private static final String MSG_WEIGHT_NOT_DEFINED = "وزن پیش فاکتور تعریف نشده است";
	private static final String MSG_ORDER_DATE_REQUIRED = "ورود تاریخ سفارش اجباری است";
	private static final String MSG_ISSUTYPE_NOT_DEFINED = "نوع پیش فاکتور صادره مشخص نشده است";
	private static final String MSG_ISSUTYPE_INVALID = "نوع پیش فاکتور صادره نامعتبر است. مقادیر مجاز: LETTER_OF_CREDIT_OPENING, BANK_GUARANTEE, CASH, CASH_DEPOSIT_RECEIPT, FROM_CREDIT_FACILITIES, GAM_BONDS, EXTRA_BILL_OF_EXCHANGE";
	private static final Set<ProformaIssueType> VALID_ISSUE_TYPES = EnumSet.of(
			ProformaIssueType.LETTER_OF_CREDIT_OPENING,
			ProformaIssueType.BANK_GUARANTEE,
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


	private static final Set<WorkflowApproveStatus> BLOCKING_STATUSES =
			EnumSet.of(WorkflowApproveStatus.ACCEPTED, WorkflowApproveStatus.IN_PROGRESS);
	private final GoodsService goodsService;
	private final LoadingPlaceRepository loadingPlaceRepository;
	private final ProformaDetailRepository proformaDetailRepository;
	private final ProformaMasterRepository proformaMasterRepository;
	private final RemittanceProcessService remittanceProcessService;
	private final PreciousMetalRepository preciousMetalRepository;
	private final IMETradeRepository imeTradeRepository;
	private final CustomerRepository customerRepository;
	private final RemittanceSulfuricAcidDataProviderRepository remittanceSulfuricAcidDataProviderRepository;
	private final RemittanceMasterRepository remittanceMasterRepository;
	private final GaamRepository gaamRepository;
	private final LcRepository lcRepository;
	private final ExtraBillRepository extraBillRepository;
	private final PMSCustomerService pmsCustomerService;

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
			pmsCustomerService.findByEconomicCodeOrRegisterNumber(customer.getEconomicCode(), customer.getRegisterNumber());
			return List.of();
		} catch (InternalSaleCustomException e) {
			errors.add(e.getMessage());
		}

		return errors;
	}


	private boolean hasCredit(RemittanceCreateDto dto) {
		if (dto.getSourceType() != RemittanceSourceType.PROFORMA) return true;

		List<String> errors = new ArrayList<>();
		ProformaDetailModel proformaDetail = fetchProformaDetail(dto.getTradeId(), errors);

		ProformaMasterModel masterModel = proformaMasterRepository.findById(proformaDetail.getProformaMasterId())
				.orElseThrow(() -> new InternalSaleCustomException.ValidationException(
						INVALID_REMITTANCE_DATA_MESSAGE));

		if (masterModel.getProformaIssueType() == ProformaIssueType.CASH || masterModel.getProformaIssueType() == ProformaIssueType.CASH_DEPOSIT_RECEIPT || masterModel.getProformaIssueType() == ProformaIssueType.FROM_CREDIT_FACILITIES)
			return true;

		var gaam = (long) gaamRepository.findByMasterId(masterModel.getId()).size();
		var lc = (long) lcRepository.findByMasterId(masterModel.getId()).size();
		var extra = (long) extraBillRepository.findByMasterId(masterModel.getId()).size();

		if (gaam + lc + extra < 1) {
			throw new InternalSaleCustomException.ValidationException(INVALID_REMITTANCE_CREDIT, errors);
		}
		return true;
	}

	@Override
	public void validateCreateProformaRemittance(RemittanceCreateDto dto) {

		if (!hasCredit(dto)) throw new InternalSaleCustomException.ValidationException(INVALID_REMITTANCE_CREDIT);
		validateUserCanStartProcess();
		List<String> errors = new ArrayList<>();

		boolean alreadyInWorkflow = remittanceMasterRepository.findById(dto.getTradeId())
				.map(RemittanceMasterModel::getWorkflowApproveStatus)
				.filter(BLOCKING_STATUSES::contains)
				.isPresent();

		if (alreadyInWorkflow) {
			throw new InternalSaleCustomException.ValidationException(INVALID_REMITTANCE_DATA_MESSAGE, errors);
		}

		ProformaDetailModel proformaDetail = fetchProformaDetail(dto.getTradeId(), errors);

		ProformaMasterModel masterModel = proformaMasterRepository.findById(proformaDetail.getProformaMasterId())
				.orElseThrow(() -> new InternalSaleCustomException.ValidationException(
						INVALID_REMITTANCE_DATA_MESSAGE));

		if (masterModel.getWorkflowApproveStatus() != WorkflowApproveStatus.ACCEPTED) {
			errors.add(MSG_PROFORMA_NOT_APPROVED);
			throw new InternalSaleCustomException.ValidationException(INVALID_REMITTANCE_DATA_MESSAGE, errors);
		}

		if (isPreciousMetal(masterModel.getGoodId())) {
			validatePreciousMetal(dto, masterModel.getGoodId(), errors);
		}
		validateLoadingPlace(dto.getLoadingPortId(), errors);


		if (!errors.isEmpty()) {
			throw new InternalSaleCustomException.ValidationException(INVALID_REMITTANCE_DATA_MESSAGE, errors);
		}
	}

	@Override
	public void validateCreateTradeRemittance(RemittanceCreateDto dto) {

		validateUserCanStartProcess();
		List<String> errors = new ArrayList<>();
		IMETradeModel trade = fetchTrade(dto.getTradeId(), errors);

		if(!validateCustomer(trade.getPaymentCode()).isEmpty()){
			throw new InternalSaleCustomException.ValidationException(INVALID_REMITTANCE_DATA_MESSAGE, errors);
		}

		if (dto.getValidityDate() == null) {
			throw new InternalSaleCustomException.ValidationException(INVALID_REMITTANCE_VALIDITY_DATE, errors);
		}

		if ("نامشخص".equals(trade.getSettlementTypeDesc())) {
			throw new InternalSaleCustomException.DuplicateEntityException(MSG_SETTLEMENT_TYPE_UNKNOWN);
		}

		validateLoadingPlace(dto.getLoadingPortId(), errors);
		if (!errors.isEmpty()) {
			throw new InternalSaleCustomException.ValidationException(INVALID_REMITTANCE_DATA_MESSAGE, errors);
		}
	}


	@Override
	public void validateCreateSulfuricAcidRemittance(RemittanceCreateDto dto) {
		validateUserCanStartProcess();
		RemittanceSulfuricAcidDataProviderModel trade = remittanceSulfuricAcidDataProviderRepository
				.findFirstByIdOrderByContractDateDesc(dto.getTradeId())
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(MSG_TRADE_NOT_FOUND_BY_ID));
		CustomerModel customer = customerRepository.findById(trade.getCustomerId())
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(MSG_CUSTOMER_NOT_FOUND));

		if (customer.getEconomicCode() == null || customer.getEconomicCode().isBlank()) {
			throw new InternalSaleCustomException.ValidationException(MSG_CUSTOMER_ECONOMIC_CODE_NOT_REGISTERED);
		}
	}

	private boolean isPreciousMetal(long goodId) {
		return preciousMetalRepository.existsById(goodId);

	}

	private IMETradeModel fetchTrade(Long tradeId, List<String> errors) {
		return imeTradeRepository.findFirstByIdOrderByContractDateDesc(tradeId)
				.orElseThrow(() -> {
					errors.add(MSG_TRADE_NOT_FOUND_BY_ID);
					return new InternalSaleCustomException.ValidationException(INVALID_REMITTANCE_DATA_MESSAGE, errors);
				});
	}

	private ProformaDetailModel fetchProformaDetail(Long tradeId, List<String> errors) {
		return proformaDetailRepository.findById(tradeId)
				.orElseThrow(() -> {
					errors.add(MSG_PROFORMA_NOT_FOUND_BY_ID);
					return new InternalSaleCustomException.ValidationException(INVALID_REMITTANCE_DATA_MESSAGE, errors);
				});
	}

	private void validatePreciousMetal(RemittanceCreateDto dto, Long goodId, List<String> errors) {
		if (goodsService.isPreciousMetal(goodId) && dto.getNetWeight() == null) {
			errors.add(MSG_NET_WEIGHT_REQUIRED);
		}
	}

	private void validateLoadingPlace(Long loadingPortId, List<String> errors) {
		if (!loadingPlaceRepository.existsById(loadingPortId)) {
			errors.add(MSG_LOADING_PLACE_INVALID);
		}
	}

	private void validateUserCanStartProcess() {
		if (!remittanceProcessService.canStartProcess())
			throw new InternalSaleCustomException.AccessDeniedException("شما امکان شروع فرایند را ندارید");

	}

}