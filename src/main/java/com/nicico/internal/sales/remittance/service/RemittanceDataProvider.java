package com.nicico.internal.sales.remittance.service;

import com.nicico.internal.sales.remittance.dto.RemittanceCreateDto;
import com.nicico.internal.sales.remittance.enums.RemittanceSourceType;
import com.nicico.internal.sales.remittance.model.RemittanceMasterModel;

import java.util.Date;

public interface RemittanceDataProvider {

	RemittanceMasterModel getRemittanceFromProforma(RemittanceCreateDto request);

	RemittanceMasterModel getRemittanceFromTrade(RemittanceCreateDto request);

	RemittanceMasterModel getRemittanceFromSulfuricAcid(RemittanceCreateDto request);

	String getLotNumber(Long tradeId, RemittanceSourceType sourceType);

	String getLotNumber(Long tradeId);

	String extractLotNumber(String paymentCode);

	Date lastDeliveryDeadline(RemittanceCreateDto request);

	String processGoodName(Long tradeId);
}
