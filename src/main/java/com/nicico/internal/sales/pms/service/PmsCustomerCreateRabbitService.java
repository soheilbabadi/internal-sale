package com.nicico.internal.sales.pms.service;

import com.nicico.internal.sales.customer.model.CustomerModel;
import com.nicico.internal.sales.pms.dto.PMSCreateCustomerDto;

public interface PmsCustomerCreateRabbitService {
	void createCustomer(Long customerId);
}
