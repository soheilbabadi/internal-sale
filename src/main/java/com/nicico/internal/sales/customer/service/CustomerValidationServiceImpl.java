package com.nicico.internal.sales.customer.service;

import com.nicico.internal.sales.customer.dto.CustomerContactDto;
import com.nicico.internal.sales.customer.dto.CustomerDTO;
import com.nicico.internal.sales.customer.dto.CustomerMapper;
import com.nicico.internal.sales.customer.repository.CustomerRepository;
import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.pms.service.PMSCustomerService;
import com.nicico.internal.sales.util.TextUtility;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CustomerValidationServiceImpl implements CustomerValidationService {

	private static final String MSG_NAME_REQUIRED = "نام مشتری الزامی است";
	private static final String MSG_NATIONAL_CODE_REQUIRED = "شناسه ملی الزامی است";
	private static final String MSG_NATIONAL_CODE_INVALID = "شناسه ملی باید 12 رقم باشد";
	private static final String MSG_CUSTOMER_EXISTS = "این مشتری قبلا ثبت شده است";
	private static final String MSG_ECONOMIC_CODE_REQUIRED = "کد اقتصادی (economicCode) مشتری الزامی است";
	private static final String MSG_ECONOMIC_CODE_INVALID = "کد اقتصادی باید 12 رقم باشد";
	private static final String MSG_REGISTER_NUMBER_REQUIRED = "شماره ثبت (registerNumber) مشتری الزامی است";
	private static final String MSG_CONTACT_ADDRESS_REQUIRED = "آدرس مشتری الزامی است";
	private static final String MSG_CONTACT_MOBILE_REQUIRED = "شماره موبایل مشتری الزامی است";
	private static final String MSG_CONTACT_EMAIL_REQUIRED = "ایمیل مشتری الزامی است";
	private static final String MSG_INVALID_DATA = "اطلاعات مشتری نادرست است";

	// Customer validation format messages
	private static final String MSG_PHONE_INVALID = "شماره تلفن باید فقط شامل رقم و بین ۸ تا ۱۱ رقم باشد";
	private static final String MSG_POSTCODE_INVALID = "کد پستی باید ده رقم باشد";
	private static final String MSG_MOBILE_INVALID = "شماره موبایل باید با ۰۹ شروع شده و ۱۱ رقم باشد";
	private static final String MSG_EMAIL_INVALID = "ایمیل معتبر نیست";

	// Customer Contact validation messages
	private static final String MSG_CONTACT_PHONE_REQUIRED = "شماره تماس اجباری است";
	private static final String MSG_CONTACT_POSTCODE_REQUIRED = "کد پستی اجباری است";
	private static final String MSG_CONTACT_POSTCODE_INVALID = "کد پستی باید ده رقم باشد";
	private static final String MSG_CONTACT_ADDRESS_REQUIRED_MSG = "آدرس اجباری است";
	private static final String MSG_CONTACT_EMAIL_REQUIRED_MSG = "ایمیل اجباری است";
	private static final String MSG_CONTACT_EMAIL_INVALID = "ایمیل معتبر نیست";
	private static final String MSG_CONTACT_MOBILE_REQUIRED_MSG = "شماره موبایل اجباری است";
	private static final String MSG_CONTACT_MOBILE_INVALID = "شماره موبایل معتبر نیست";

	private final CustomerRepository customerRepository;
	private final PMSCustomerService pmsCustomerService;
	private final CustomerMapper customerMapper;

	@Override
	public List<String> validateCreateCustomer(CustomerDTO.Create requestDto) {
		List<String> errors = new ArrayList<>();

		if (isBlank(requestDto.getName())) {
			errors.add(MSG_NAME_REQUIRED);
		} else if (hasSimilarName(requestDto.getName())) {
			errors.add(MSG_CUSTOMER_EXISTS);
		}

		if (isBlank(requestDto.getNationalCode())) {
			errors.add(MSG_NATIONAL_CODE_REQUIRED);
		} else {
			if (!requestDto.getNationalCode().matches("\\d{12}")) {
				errors.add(MSG_NATIONAL_CODE_INVALID);
			}
			if (customerRepository.existsByNationalCode(requestDto.getNationalCode())) {
				errors.add(MSG_CUSTOMER_EXISTS);
			}
		}

		errors.addAll(validateCustomerFields(requestDto));

		throwIfErrors(errors);
		return errors;
	}

	@Override
	public List<String> validateUpdateCustomer(Long id, CustomerDTO.Create requestDto) {
		List<String> errors = new ArrayList<>();

		if (isBlank(requestDto.getName())) {
			errors.add(MSG_NAME_REQUIRED);
		}

		if (isBlank(requestDto.getNationalCode())) {
			errors.add(MSG_NATIONAL_CODE_REQUIRED);
		} else {
			if (!requestDto.getNationalCode().matches("\\d{12}")) {
				errors.add(MSG_NATIONAL_CODE_INVALID);
			}
			// کد ملی متعلق به مشتری دیگری نباشد (خود مشتری مستثنا است)
			customerRepository.findByNationalCode(requestDto.getNationalCode())
					.filter(existing -> !existing.getId().equals(id))
					.ifPresent(existing -> errors.add(MSG_CUSTOMER_EXISTS));
		}

		errors.addAll(validateCustomerFields(requestDto));

		throwIfErrors(errors);
		return errors;
	}

	@Override
	public List<String> validateCreateCustomerContact(CustomerContactDto.Create requestDto) {
		List<String> errors = new ArrayList<>();
		collectContactErrors(requestDto, false, errors);
		throwIfErrors(errors);
		return errors;
	}

	@Override
	public List<String> validateUpdateCustomerContact(CustomerContactDto.Create requestDto) {
		List<String> errors = new ArrayList<>();
		collectContactErrors(requestDto, true, errors);
		throwIfErrors(errors);
		return errors;
	}

	private void collectContactErrors(CustomerContactDto.Create requestDto, boolean requireAddress, List<String> errors) {
		if (requestDto.getPhone() == null || requestDto.getPhone().isBlank()) {
			errors.add(MSG_CONTACT_PHONE_REQUIRED);
		}

		if (requireAddress && (requestDto.getAddress() == null || requestDto.getAddress().isBlank())) {
			errors.add(MSG_CONTACT_ADDRESS_REQUIRED_MSG);
		}

		if (requestDto.getPostCode() == null || requestDto.getPostCode().isBlank()) {
			errors.add(MSG_CONTACT_POSTCODE_REQUIRED);
		} else if (!requestDto.getPostCode().matches("\\d{10}")) {
			errors.add(MSG_CONTACT_POSTCODE_INVALID);
		}

		if (requestDto.getEmail() == null || requestDto.getEmail().isBlank()) {
			errors.add(MSG_CONTACT_EMAIL_REQUIRED_MSG);
		} else if (!isValidEmail(requestDto.getEmail())) {
			errors.add(MSG_CONTACT_EMAIL_INVALID);
		}

		if (requestDto.getMobile() == null || requestDto.getMobile().isBlank()) {
			errors.add(MSG_CONTACT_MOBILE_REQUIRED_MSG);
		} else if (!requestDto.getMobile().matches("^09\\d{9}$")) {
			errors.add(MSG_CONTACT_MOBILE_INVALID);
		}
	}

	private List<String> validateCustomerFields(CustomerDTO.Create requestDto) {
		List<String> errors = new ArrayList<>();

		if (requestDto.getPhone() == null || requestDto.getPhone().isBlank()) {
			requestDto.setPhone(requestDto.getMobile());
//			errors.add(MSG_CONTACT_PHONE_REQUIRED);
		}

		if (requestDto.getEconomicCode() == null || requestDto.getEconomicCode().isBlank()) {
			errors.add(MSG_ECONOMIC_CODE_REQUIRED);
		} else if (!requestDto.getEconomicCode().matches("\\d{12}")) {
			errors.add(MSG_ECONOMIC_CODE_INVALID);
		}

		if (requestDto.getRegisterNumber() == null || requestDto.getRegisterNumber().isBlank()) {
			errors.add(MSG_REGISTER_NUMBER_REQUIRED);
		}

		if (requestDto.getPostCode() == null || requestDto.getPostCode().isBlank()) {
			errors.add(MSG_CONTACT_POSTCODE_REQUIRED);
		} else if (!requestDto.getPostCode().matches("\\d{10}")) {
			errors.add(MSG_POSTCODE_INVALID);
		}

		if (requestDto.getAddress() == null || requestDto.getAddress().isBlank()) {
			errors.add(MSG_CONTACT_ADDRESS_REQUIRED);
		}

		if (requestDto.getMobile() == null || requestDto.getMobile().isBlank()) {
			errors.add(MSG_CONTACT_MOBILE_REQUIRED);
		} else if (!requestDto.getMobile().matches("^09\\d{9}$")) {
			errors.add(MSG_MOBILE_INVALID);
		}

		if (requestDto.getEmail() == null || requestDto.getEmail().isBlank()) {
			errors.add(MSG_CONTACT_EMAIL_REQUIRED);
		} else if (!isValidEmail(requestDto.getEmail())) {
			errors.add(MSG_EMAIL_INVALID);
		}

//		errors.addAll(validatePmsCustomer(requestDto.getEconomicCode(), requestDto.getRegisterNumber()));

		return errors;
	}

	private List<String> validatePmsCustomer(String economicCode, String registerNumber) {
		try {
			pmsCustomerService.findByEconomicCodeOrRegisterNumber(economicCode, registerNumber);
			return List.of();
		} catch (InternalSaleCustomException e) {
			return List.of(e.getMessage());
		}
	}

	private boolean isValidEmail(String email) {
		String emailRegex = "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$";
		return email != null && email.matches(emailRegex);
	}

	private static boolean isBlank(String value) {
		return value == null || value.isBlank();
	}

	private void throwIfErrors(List<String> errors) {
		if (!errors.isEmpty()) {
			throw new InternalSaleCustomException.ValidationException(MSG_INVALID_DATA, errors);
		}
	}

	private boolean hasSimilarName(String name) {
		return customerRepository.findAll().stream().anyMatch(customer -> TextUtility.getSimilarity(customer.getName(), name) > 99.0);
	}
}
