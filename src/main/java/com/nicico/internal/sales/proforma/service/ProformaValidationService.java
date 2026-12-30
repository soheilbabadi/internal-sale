package com.nicico.internal.sales.proforma.service;

import com.nicico.internal.sales.customer.model.CustomerModel;
import com.nicico.internal.sales.proforma.dto.*;
import com.nicico.internal.sales.reversal.dto.ProformaReversalCreateRequest;

import java.util.List;

public interface ProformaValidationService {

	List<String> validateProformaData(PerfomaCreateRequest requestDto);

	List<String> validateProformaData(BaseOrderRequest requestDto);

	List<String> validateProformaData(PreciousMetalProfomaCreateRequest requestDto);

	List<String> validateProformaData(ProformaReversalCreateRequest requestDto);

	void validateDate(PerfomaCreateRequest requestDto);

	void validateDate(CashSaleCreateRequest requestDto);

	List<String> validateReversal(Long masterId);

	boolean canStartReversal(Long contractNo);

	List<String> validateCashSaleData(CashSaleCreateRequest requestDto);

	List<String> validateCashDepositData(CashDepositCreateRequest requestDto);

	List<String> validateMixedProforma(MixedProformaRequest requestDto);

	List<String> validateCustomer(String paymentCode);

	/**
	 * Validates the customer identified by the given national code and returns the customer model.
	 */
	CustomerModel validateAndGetCustomer(String nationalCode);

	/**
	 * Validates the calculated precious-metal good item weights and amounts.
	 */
	void validateNetWeight(ProformaModelHelper.PreciousGoodItemCalculation calc);
}
