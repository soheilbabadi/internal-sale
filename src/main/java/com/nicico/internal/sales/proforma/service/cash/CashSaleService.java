package com.nicico.internal.sales.proforma.service.cash;

import com.nicico.internal.sales.proforma.dto.CashSaleCreateRequest;
import com.nicico.internal.sales.reversal.dto.ProformaReversalCreateRequest;
import com.nicico.internal.sales.proforma.model.ProformaDetailModel;

import java.util.List;

public interface CashSaleService {
	String create(CashSaleCreateRequest requestDto);

	/**
	 * ساخت ردیف های پیش فاکتور فروش نقدی (به همراه لیست کالاهای هر ردیف) بر اساس درخواست فیش واریزی نقدی،
	 * بدون ذخیره سازی و بدون ایجاد مستر و فرآیند.
	 */
	List<ProformaDetailModel> generatePureDetail(ProformaReversalCreateRequest requestDto);
}
