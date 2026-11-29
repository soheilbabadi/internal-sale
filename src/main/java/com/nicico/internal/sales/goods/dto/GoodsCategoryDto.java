package com.nicico.internal.sales.goods.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "اطلاعات دسته‌بندی کالا با ویژگی‌ها")
public class GoodsCategoryDto {

	@Schema(description = "شناسه/نام ثابت دسته‌بندی کالا", example = "COPPER_CATHODE")
	private String name;

	@Schema(description = "عنوان فارسی دسته‌بندی کالا", example = "مس کاتد")
	private String title;
}
