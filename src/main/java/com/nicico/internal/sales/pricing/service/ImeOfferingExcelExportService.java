package com.nicico.internal.sales.pricing.service;

import java.io.IOException;
import java.math.BigDecimal;

public interface ImeOfferingExcelExportService {

	/**
	 * تولید فایل اکسل رسمی عرضه در بورس کالا بر مبنای مستر نامه آنالیز و ردیف‌های مربوطه
	 *
	 * @param masterId       شناسه نامه آنالیز آزمایشگاه
	 * @param competitionPct درصد رقابت بورس کالا (اختیاری؛ پیش‌فرض صفر)
	 * @return محتوای بایت فایل اکسل xlsx
	 */
	byte[] exportImeOfferingExcel(Long masterId, BigDecimal competitionPct) throws IOException;

	/**
	 * تولید فایل اکسل تجمیعی عرضه در بورس کالا برای کلیه نامه‌ها و ردیف‌های آنالیز یک تاریخ عرضه مشخص
	 *
	 * @param persianOfferDate تاریخ عرضه شمسی (مثلاً 1405/06/15)
	 * @param competitionPct   درصد رقابت بورس کالا (اختیاری؛ پیش‌فرض صفر)
	 * @return محتوای بایت فایل اکسل xlsx کامل شامل تمامی ستون‌های مالی، عیارها و ارزش افزوده
	 */
	byte[] exportImeOfferingExcelByOfferDate(String persianOfferDate, BigDecimal competitionPct) throws IOException;
}
