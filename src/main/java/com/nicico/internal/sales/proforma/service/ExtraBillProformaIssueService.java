package com.nicico.internal.sales.proforma.service;

import com.nicico.internal.sales.proforma.dto.PerfomaCreateRequest;
import com.nicico.internal.sales.proforma.dto.ProformaResponseDto;
import com.nicico.internal.sales.reversal.dto.ProformaReversalCreateRequest;
import com.nicico.internal.sales.proforma.model.ProformaDetailModel;

import java.util.List;

public interface ExtraBillProformaIssueService {

	String create(PerfomaCreateRequest requestDto);

	/**
	 * ساخت ردیف های پیش فاکتور (به همراه لیست کالاهای هر ردیف) بر اساس درخواست فیش واریزی نقدی،
	 * بدون ذخیره سازی و بدون ایجاد مستر و فرآیند.
	 */
	List<ProformaDetailModel> generatePureDetail(ProformaReversalCreateRequest requestDto);


	ProformaResponseDto getDetailByContractNo(Long contractNo);

	default ProformaResponseDto getByContractNo(Long contractNo) {
		return getDetailByContractNo(contractNo);
	}


	ProformaResponseDto updateProformaExtraBillPercent(Long contractNo);


}

