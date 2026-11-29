package com.nicico.internal.sales.goods.enums;

import lombok.Getter;

@Getter
public enum GoodsCategory {
	COPPER_CATHODE("مس کاتد"),
	COPPER_WIRE_ROD_8MM("مس مفتول 8 میلی متری"),
	COPPER_CONCENTRATE("کنسانتره مس"),
	MOLYBDENUM_OXIDE("اکسید مولیبدن"),
	COPPER_LEACHING_CATHODE("کاتد لیچینگ"),
	PRECIOUS_METALS_CONCENTRATE("کنسانتره فلزات گرانبها"),
	SULFUR_MOLYBDENUM("سولفور مولیبدن"),
	GRANULATED_SLAG("سرباره گرانوله"),
	SULFURIC_ACID("اسید سولفوریک");

	private final String title;

	GoodsCategory(String title) {
		this.title = title;
	}
}
