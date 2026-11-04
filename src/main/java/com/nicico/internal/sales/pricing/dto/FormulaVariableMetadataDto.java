package com.nicico.internal.sales.pricing.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Schema(description = "دسته‌بندی متادیتای متغیرهای فرمول قیمت‌گذاری برای واسط کاربری")
public class FormulaVariableMetadataDto implements Serializable {

	@Schema(description = "کد دسته‌بندی منبع داده")
	private String category;

	@Schema(description = "عنوان فارسی دسته‌بندی")
	private String categoryTitle;

	@Builder.Default
	@Schema(description = "فهرست متغیرها و فیلدهای قابل استفاده در فرمول")
	private List<FieldInfo> fields = new ArrayList<>();

	@Data
	@Builder
	@AllArgsConstructor
	@NoArgsConstructor
	@Schema(description = "اطلاعات هر متغیر یا فیلد")
	public static class FieldInfo implements Serializable {

		@Schema(description = "نام متغیر در موتور SpEL")
		private String name;

		@Schema(description = "عنوان فارسی جهت نمایش در فرانت‌اند")
		private String title;

		@Schema(description = "نوع داده فیلد")
		private String type;

		@Schema(description = "واحد اندازه‌گیری (درصد، ریال، دلار، کیلوگرم و ...)")
		private String unit;

		@Schema(description = "آیا فیلد هدف محاسباتی است یا ورودی خام")
		private boolean targetCalculated;
	}
}
