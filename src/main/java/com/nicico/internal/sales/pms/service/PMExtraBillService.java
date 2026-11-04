package com.nicico.internal.sales.pms.service;

import com.nicico.internal.sales.extrabill.dto.ProformaBankBillDto;
import com.nicico.internal.sales.extrabill.model.ExtraBankBillModel;

import java.util.List;

public interface PMExtraBillService {
	void createPMSExtraBill(Long proformaMasterId, String username, boolean resend);

	void createPMSExtraBill(Long lcID, boolean resend);

	void sendExtraBankBillModelToPMS(ExtraBankBillModel model, String username);

	void updatePmsExtraBill(String pmsId, String username);

	void savePmsId(Long lcId, String pmsLcId);

	List<ProformaBankBillDto.Info> findExtraBillWithoutPmsId();
}
