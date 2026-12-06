package com.nicico.internal.sales.pms.service;

import com.nicico.internal.sales.remittance.dto.RemittanceMasterDto;
import com.nicico.internal.sales.remittance.model.RemittanceMasterModel;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;

public interface PMSRemittanceService {
	void create(Long remittanceId, String username, boolean resend) ;

	void create(RemittanceMasterModel remittance);

	void update(Long remittanceId, String username) throws IOException;

	void pmsRemittanceValidationErrorList(List<String> errors,
	                                      String customerEconomicCode,
	                                      String customerNationalCode,
	                                      String goodsName,
	                                      String issueDate,
	                                      BigDecimal amount
	);

	List<RemittanceMasterDto.Info> fixRemittanceWithoutPmsId()  ;
}
