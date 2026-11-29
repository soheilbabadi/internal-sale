package com.nicico.internal.sales.pricing.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;

@AllArgsConstructor
@NoArgsConstructor
@Data
public class LastUsdRateInfo implements Serializable {

	@Serial
	private static final long serialVersionUID = 4852917364019283746L;

	@Schema(description = "تاریخ شمسی  (مثال: 1403/01/29)")
	private String persianShortDate;

	@Schema(description = "نرخ USD/IRR(خرید)")
	private BigDecimal usdBuyRate;

	@Schema(description = "نرخ USD/IRR(فروش)")
	private BigDecimal usdSellRate;

	@Schema(description = "میانگین نرخ USD/IRR")
	private BigDecimal averageRate;
}

