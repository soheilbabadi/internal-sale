package com.nicico.internal.sales.proforma.service;

import com.nicico.internal.sales.proforma.dto.PreciousMetalProfomaCreateRequest;
import com.nicico.internal.sales.proforma.dto.ProformaModelResponse;
import com.nicico.internal.sales.reversal.dto.ProformaReversalCreateRequest;
import com.nicico.internal.sales.proforma.model.ProformaDetailModel;
import com.nicico.internal.sales.proforma.model.ProformaMasterModel;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

public interface PreciousMetalService {
	String create(PreciousMetalProfomaCreateRequest requestDto);

	@Transactional
	ProformaMasterModel createProformaMaster(PreciousMetalProfomaCreateRequest requestDto);

	ProformaModelResponse getContractDetail(PreciousMetalProfomaCreateRequest requestDto);

	boolean isPreciousMetalByPaymentCode(String paymentCode);

	/**
	 * ساخت ردیف های پیش فاکتور (به همراه لیست کالاهای هر ردیف) بر اساس درخواست فیش واریزی نقدی،
	 * بدون ذخیره سازی و بدون ایجاد مستر و فرآیند.
	 */
	List<ProformaDetailModel> generatePureDetail(ProformaReversalCreateRequest requestDto);
}
