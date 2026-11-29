package com.nicico.internal.sales.customer.service;

import com.nicico.copper.common.domain.criteria.SearchUtil;
import com.nicico.copper.common.dto.search.SearchDTO;
import com.nicico.copper.core.SecurityUtil;
import com.nicico.internal.sales.customer.dto.CustomerContactDto;
import com.nicico.internal.sales.customer.dto.CustomerContactMapper;
import com.nicico.internal.sales.customer.model.CustomerContactModel;
import com.nicico.internal.sales.customer.model.CustomerModel;
import com.nicico.internal.sales.customer.repository.CustomerContactRepository;
import com.nicico.internal.sales.customer.repository.CustomerRepository;
import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.util.TextUtility;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class CustomerContactServiceImpl implements CustomerContactService {
	private static final String MSG_CUSTOMER_NOT_FOUND = "اطلاعات مشتری وجود ندارد";
	private static final String MSG_ADDRESS_REQUIRED = "آدرس اجباری است";
	private static final String MSG_EMAIL_REQUIRED = "ایمیل اجباری است";
	private static final String MSG_MOBILE_REQUIRED = "شماره موبایل اجباری است";
	private static final String MSG_POST_CODE_REQUIRED = "کد پستی اجباری است";

	private final CustomerContactRepository repository;
	private final CustomerContactMapper mapper;
	private final CustomerRepository customerRepository;

	@Override
	@Transactional(isolation = Isolation.READ_COMMITTED)
	public CustomerContactDto.Create save(CustomerContactDto.Create request) {
		var customer = customerRepository.findById(request.getCustomerId())
				.orElseThrow(() -> new InternalSaleCustomException.ValidationException(
						MSG_CUSTOMER_NOT_FOUND));
		if (customer.getAddress() == null || customer.getEmail() == null || customer.getMobile() == null || customer.getPostCode() == null) {
			request.setDefault(true);
		}
		request.setValid(true);
		CustomerContactModel model = mapper.fromDTO(request);
		repository.saveAndFlush(model);
		setDefaultContact(model);
		if (syncCustomerContactFields(customer, request)) {
			customer.setLastModifiedDate(new Date());
			customer.setLastModifiedBy((SecurityUtil.getUsername()));
			customerRepository.saveAndFlush(customer);
		}
		return mapper.toDTO(model);
	}

	@Override
	public SearchDTO.SearchRs<CustomerContactDto.Create> filterByCustomer(long customerId, SearchDTO.SearchRq request) {
		request.setCount(1000);
		var result = SearchUtil.search(repository, request, mapper::toDTO);
		result.getList().removeIf(customer -> !customer.isValid() || customer.getCustomerId() != customerId);
		return result;
	}

	@Override
	public void delete(Long id) {
		var customer = repository.findById(id)
				.orElseThrow(() -> new InternalSaleCustomException.ValidationException(
						"اطلاعات تماس مشتری پیدا نشد"));
		if (customer.isDefault()) {
			throw new InternalSaleCustomException.ValidationException(
					"امکان حذف اطلاعات تماس پیشفرض وجود ندارد");
		}
		repository.deleteById(id);
	}

	@Override
	@Transactional(isolation = Isolation.READ_COMMITTED)
	public CustomerContactDto.Create update(Long id, CustomerContactDto.Create request) {
		var customer = customerRepository.findById(request.getCustomerId())
				.orElseThrow(() -> new InternalSaleCustomException.ValidationException(
						MSG_CUSTOMER_NOT_FOUND));

		if (request.getAddress() == null) {
			throw new InternalSaleCustomException.ValidationException(MSG_ADDRESS_REQUIRED);
		}
		if (request.getEmail() == null) {
			throw new InternalSaleCustomException.ValidationException(MSG_EMAIL_REQUIRED);
		}
		if (request.getMobile() == null) {
			throw new InternalSaleCustomException.ValidationException(MSG_MOBILE_REQUIRED);
		}
		if (request.getPostCode() == null) {
			throw new InternalSaleCustomException.ValidationException(MSG_POST_CODE_REQUIRED);
		}

		request.setAddress(TextUtility.reformatAddress(request.getAddress()));
		var contactModel = repository.findById(id)
				.orElseThrow(() -> new InternalSaleCustomException.ValidationException(
						"اطلاعات تماس مشتری پیدا نشد"));
		BeanUtils.copyProperties(request, contactModel, "id");
		var updatedCustomer = repository.saveAndFlush(contactModel);
		if (updatedCustomer.isDefault()) {
			setDefaultContact(contactModel);
		}
		if (syncCustomerContactFields(customer, request)) {
			customer.setLastModifiedDate(new Date());
			customer.setLastModifiedBy((SecurityUtil.getUsername()));
			customerRepository.saveAndFlush(customer);
		}
		return mapper.toDTO(updatedCustomer);
	}

	private boolean syncCustomerContactFields(CustomerModel customer, CustomerContactDto.Create request) {
		boolean changed = false;
		if (!Objects.equals(customer.getPhone(), request.getPhone())) {
			customer.setPhone(request.getPhone());
			changed = true;
		}
		if (!Objects.equals(customer.getPostCode(), request.getPostCode())) {
			customer.setPostCode(request.getPostCode());
			changed = true;
		}
		if (!Objects.equals(customer.getEmail(), request.getEmail())) {
			customer.setEmail(request.getEmail());
			changed = true;
		}
		if (!Objects.equals(customer.getMobile(), request.getMobile())) {
			customer.setMobile(request.getMobile());
			changed = true;
		}
		if (!Objects.equals(customer.getAddress(), request.getAddress())) {
			customer.setAddress(request.getAddress());
			changed = true;
		}
		return changed;
	}

	public void setDefaultContact(CustomerContactModel contact) {
		var otherContacts = repository.findAllByCustomerId(contact.getCustomerId());
		otherContacts.forEach(c -> {
			if (!Objects.equals(c.getId(), contact.getId())) {
				c.setDefault(false);
				repository.saveAndFlush(c);
			}
		});
		contact.setDefault(true);
		repository.save(contact);
		var customer = customerRepository.findById(contact.getCustomerId())
				.orElseThrow(() -> new InternalSaleCustomException.ValidationException(
						MSG_CUSTOMER_NOT_FOUND));
		customer.setAddress(contact.getAddress());
		customer.setEmail(contact.getEmail());
		customer.setPhone(contact.getPhone());
		customer.setCoordinator(contact.getCoordinator());
		customer.setPostCode(contact.getPostCode());
		customer.setMobile(contact.getMobile());
		customerRepository.save(customer);
	}
}