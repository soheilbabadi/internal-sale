package com.nicico.internal.sales.proforma.service;

import com.nicico.internal.sales.proforma.dto.PreciousMetalProfomaCreateRequest;
import com.nicico.internal.sales.reversal.dto.ProformaReversalCreateRequest;
import com.nicico.internal.sales.proforma.model.ProformaDetailModel;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

public interface PreciousMetalExtraBillService {
	@Transactional
	String create(PreciousMetalProfomaCreateRequest requestDto);



	@Transactional(readOnly = true)
	List<ProformaDetailModel> generatePureDetail(ProformaReversalCreateRequest requestDto);
}
