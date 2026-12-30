package com.nicico.internal.sales.reversal.dto;

import com.nicico.internal.sales.proforma.model.ProformaMasterModel;
import lombok.Builder;
import lombok.Getter;

/**
 * نتیجه آماده سازی اعتبارسنجی ابطال: مستر یکتای قرارداد و طبقه بندی فلزات گرانبهای کالا.
 */
@Getter
@Builder
public class ReversalContext {
	private final ProformaMasterModel proformaMaster;
	private final boolean isPreciousMetal;
}