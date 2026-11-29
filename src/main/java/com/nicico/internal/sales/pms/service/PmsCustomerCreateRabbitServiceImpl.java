package com.nicico.internal.sales.pms.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nicico.internal.sales.common.properties.PMSProperties;
import com.nicico.internal.sales.common.properties.RabbitConfigPMSProperties;
import com.nicico.internal.sales.customer.model.CustomerModel;
import com.nicico.internal.sales.customer.repository.CustomerRepository;
import com.nicico.internal.sales.exception.InternalSaleCustomException;
import com.nicico.internal.sales.export.enums.EntityTypeEnum;
import com.nicico.internal.sales.export.repository.ExportNotificationConfigRepository;
import com.nicico.internal.sales.pms.dto.PMSCreateCustomerDto;
import com.nicico.internal.sales.pms.repository.PMSCustomerRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class PmsCustomerCreateRabbitServiceImpl implements PmsCustomerCreateRabbitService {

	private static final String CONFIG_NOT_FOUND_MESSAGE = "تنظیمات پیکربندی وجود ندارد";
	private static final String CUSTOMER_NOT_FOUND_MESSAGE = "مشتری یافت نشد";
	private static final String CUSTOMER_EXISTS_IN_PMS_MESSAGE = "مشتری قبلا در سیستم PMS ثبت شده است";

	private final RabbitTemplate rabbitTemplate;
	private final RabbitConfigPMSProperties rabbitConfigPMSProperties;
	private final PMSProperties pmsProperties;
	private final CustomerRepository customerRepository;
	private final PMSCustomerRepository pmsCustomerRepository;
	private final ObjectMapper objectMapper;
	private final ExportNotificationConfigRepository exportNotificationConfigRepository;

	@Override
	public void createCustomer(Long customerId) {
		if (!isPmsEnabled()) return;
		CustomerModel customer = customerRepository.findById(customerId)
				.orElseThrow(() -> new InternalSaleCustomException.ResourceNotFoundException(CUSTOMER_NOT_FOUND_MESSAGE));
		send(customer, toRequest(customer));
	}




	@RabbitListener(queues = "${rabbitmq.config.pms.queues.customer.response-queue}")
	public void pmsCreated(String message) throws JsonProcessingException {
		var response = objectMapper.readValue(message, PMSCreateCustomerDto.RabbitListenerResponseDTO.class);
		Long customerId = response.getRequest().getId();

		if (response.getResponse() == null || response.getResponse().getId() == null) {
			log.error("PMS reply for customer id {} had no pms id", customerId);
			return;
		}

		var customer = customerRepository.findById(customerId).orElse(null);
		if (customer == null) {
			log.error("PMS reply received for unknown customer id {}", customerId);
			return;
		}

		customer.setPmsCustomerCode(response.getResponse().getId());
		customerRepository.save(customer);
		pmsCustomerRepository.updatePmsCustomerMaterializedView();
	}

	private void send(CustomerModel customer, PMSCreateCustomerDto.RabbitListenerRequestDTO request) {
		if (existsInPms(customer.getEconomicCode(), customer.getRegisterNumber())) {
			throw new InternalSaleCustomException.ValidationException(CUSTOMER_EXISTS_IN_PMS_MESSAGE);
		}
		rabbitTemplate.convertAndSend(
				rabbitConfigPMSProperties.getExchange(),
				rabbitConfigPMSProperties.getQueues().getCustomer().getRoutingKey(),
				request);
	}

	private boolean existsInPms(String economicCode, String registerNumber) {
		return (isNotBlank(economicCode) && pmsCustomerRepository.existsByEconomicCode(economicCode.trim()))
				|| (isNotBlank(registerNumber) && pmsCustomerRepository.existsByRegisterNumber(registerNumber.trim()));
	}

	private boolean isPmsEnabled() {
		return Boolean.TRUE.equals(exportNotificationConfigRepository.findByEntityType(EntityTypeEnum.CUSTOMER)
				.orElseThrow(() -> new InternalSaleCustomException.ValidationException(CONFIG_NOT_FOUND_MESSAGE))
				.getSendPms());
	}

	private PMSCreateCustomerDto.RabbitListenerRequestDTO toRequest(CustomerModel customer) {
		String description = String.format("EconomicCode:%s --- NationalCode:%s ---  RegisterNumber:%s ",
				customer.getEconomicCode(), customer.getNationalCode(), customer.getRegisterNumber());
		if (isNotBlank(customer.getDescription())) {
			description = String.format("%s ------ %s", description, customer.getDescription());
		}

		return PMSCreateCustomerDto.RabbitListenerRequestDTO.builderr()
				.id(customer.getId())
				.request(PMSCreateCustomerDto.Create.builderr()
						.name(customer.getName())
						.phone(customer.getPhone())
						.address(customer.getAddress())
						.economyNumber(customer.getEconomicCode())
						.nationalCode(customer.getNationalCode())
						.postalCode(customer.getPostCode())
						.description(description)
						.user(pmsProperties.getPreFactor().getUser())
						.pass(pmsProperties.getPreFactor().getPass())
						.buildd())
				.responseRoutingKey(rabbitConfigPMSProperties.getQueues().getCustomer().getResponseRoutingKey())
				.url(pmsProperties.getCustomer().getUrl())
				.buildd();
	}

	private  boolean isNotBlank(String value) {
		return value != null && !value.isBlank();
	}
}