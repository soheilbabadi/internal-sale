package com.nicico.internal.sales.proforma.service.cash;

import com.nicico.internal.sales.proforma.dto.CashDepositCreateRequest;
import com.nicico.internal.sales.proforma.dto.CashSaleCreateRequest;
import com.nicico.internal.sales.proforma.model.ProformaDetailModel;

import java.util.List;

public interface CashDepositReceiptSaleService {

	CashDepositCreateRequest generateSuggestion(CashSaleCreateRequest cashSaleCreateRequest);

	String create(CashDepositCreateRequest requestDto);

	/**
	 * Builds the proforma detail rows (with their related good items) that a cash deposit
	 * would produce for the given request, without persisting anything.
	 * The returned detail models already have their {@code proformaGoodItemModels} list
	 * populated and each good item back-references its detail model.
	 */
	List<ProformaDetailModel> generateProformaDetails(CashDepositCreateRequest requestDto);
}

