package com.nicico.internal.sales.pms.service;

import com.nicico.internal.sales.proforma.dto.ProformaDetailDto;

import java.util.List;

public interface PMSProformaService {
	void createPreFactorFromProformaMasterId(Long proformaMasterId, String userName, boolean resend);

	void validateForCreatePreFactorFromProformaMasterId(Long proformaMasterId);

	List<ProformaDetailDto.Info> fixProformaDetailWithoutPmsId();
}
