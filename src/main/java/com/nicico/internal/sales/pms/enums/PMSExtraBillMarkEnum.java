package com.nicico.internal.sales.pms.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public enum PMSExtraBillMarkEnum {
	EXTRA_BILL,
	extra_bill,
	extrabill;

	@JsonCreator
	public static PMSExtraBillMarkEnum fromValue(String value) {
		if (value == null) {
			return null;
		}
		for (PMSExtraBillMarkEnum mark : PMSExtraBillMarkEnum.values()) {
			if (mark.name().equalsIgnoreCase(value)) {
				return mark;
			}
		}
		return null;
	}

	@JsonValue
	public String toValue() {
		return this.name().toLowerCase();
	}
}
