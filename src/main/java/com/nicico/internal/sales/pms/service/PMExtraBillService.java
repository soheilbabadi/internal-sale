package com.nicico.internal.sales.pms.service;

import com.nicico.internal.sales.extrabill.dto.ProformaBankBillDto;
import com.nicico.internal.sales.extrabill.model.ExtraBankBillModel;

import java.util.List;

public interface PMExtraBillService {
	String createPMSExtraBill(Long proformaMasterId, String username, boolean resend);

	void createPMSExtraBill(Long lcID, boolean resend);

	String sendExtraBankBillModelToPMS(ExtraBankBillModel model, String username);

	void updatePmsExtraBill(String pmsId, String username);



	List<ProformaBankBillDto.Info> fixExtraBillWithoutPmsId();
}
