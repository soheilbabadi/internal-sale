package com.nicico.internal.sales.proforma.service;

import com.nicico.internal.sales.proforma.dto.PerfomaCreateRequest;
import com.nicico.internal.sales.proforma.dto.ProformaModelResponse;
import com.nicico.internal.sales.reversal.dto.ProformaReversalCreateRequest;
import com.nicico.internal.sales.proforma.model.ProformaDetailModel;
import com.nicico.internal.sales.proforma.model.ProformaMasterModel;

import java.util.List;

/**
 * صدور پیش فاکتور با نوع گشایش اعتبار اسنادی (LETTER_OF_CREDIT_OPENING).
 * منطق و محاسبات این سرویس از ProformaContractServiceImpl و ProformaServiceImpl استخراج شده است.
 */
public interface LetterOfCreditProformaIssueService {

	/**
	 * ثبت کامل پیش فاکتور گشایش اعتبار اسنادی: اعتبارسنجی، ساخت مستر و ردیف ها،
	 * شروع فرآیند و ذخیره نهایی. شماره قرارداد تولید شده را بر می گرداند.
	 */
	String create(PerfomaCreateRequest requestDto);

	/**
	 * ساخت و ذخیره مستر و ردیف های پیش فاکتور (به همراه کالاهای هر ردیف) بدون شروع فرآیند.
	 */
	ProformaMasterModel createProformaMaster(PerfomaCreateRequest requestDto);

	/**
	 * ساخت مستر و ردیف های پیش فاکتور بدون ذخیره سازی و بدون شروع فرآیند.
	 */
	ProformaModelResponse getContractDetail(PerfomaCreateRequest requestDto);

	/**
	 * ساخت ردیف های پیش فاکتور (به همراه لیست کالاهای هر ردیف) بر اساس درخواست فیش واریزی نقدی،
	 * بدون ذخیره سازی و بدون ایجاد مستر و فرآیند.
	 */
	List<ProformaDetailModel> generatePureDetail(ProformaReversalCreateRequest requestDto);
}
