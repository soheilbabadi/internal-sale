package com.nicico.internal.sales.reversal.service;

import com.nicico.internal.sales.reversal.dto.ProformaReversalCreateRequest;

/**
 * صدور مجدد پیش فاکتور ابطال شده بر اساس مستر موجود قرارداد؛
 * ردیف های جدید تولید و روی همان مستر ثبت می شوند و مستر جدیدی ساخته نمی شود.
 */
public interface ReissueCanceledProformaService {

	String reissueCanceledProforma(ProformaReversalCreateRequest requestDto);
}