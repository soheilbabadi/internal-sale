package com.nicico.internal.sales.remittance.service;

import com.nicico.internal.sales.remittance.dto.RemittanceCreateDto;

import java.util.List;

public interface RemittanceValidation {
	void validateCreateTradeRemittance(RemittanceCreateDto dto);

	List<String> validateCustomer(String paymentCode);

	void validateCreateProformaRemittance(RemittanceCreateDto dto);

	void validateCreateSulfuricAcidRemittance(RemittanceCreateDto dto);
}
