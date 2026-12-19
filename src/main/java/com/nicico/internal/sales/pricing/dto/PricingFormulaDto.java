package com.nicico.internal.sales.pricing.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import javax.validation.constraints.NotBlank;
import java.io.Serial;
import java.io.Serializable;
import java.util.Date;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Accessors(chain = true)
public class PricingFormulaDto implements Serializable {

	@Serial
	private static final long serialVersionUID = 1L;

	private Long id;

	@NotBlank(message = "کد فرمول اجباری است")
	@Schema(description = "کد لاتین فرمول (مانند ANODE_SLIME_WITH_SE)")
	private String code;

	@NotBlank(message = "نام فرمول اجباری است")
	@Schema(description = "عنوان فارسی فرمول")
	private String name;

	@NotBlank(message = "عبارت SpEL اجباری است")
	@Schema(description = "فرمول محاسباتی SpEL")
	private String spelExpression;

	@Schema(description = "شرط اجرای فرمول (عبارت SpEL بولی - اختیاری)")
	private String conditionExpression;

	@Schema(description = "توضیحات فرمول")
	private String description;

	@Schema(description = "وضعیت فعال")
	private Boolean active = true;

	@Schema(description = "نام موجودیت هدف (مثلاً QC_ANALYSIS_ITEM)")
	private String targetEntity;

	@Schema(description = "نام فیلد هدف در انتیتی (مثلاً netDryWeight یا pricePerKgBarrel)")
	private String targetField;

	@Schema(description = "تاریخ شروع اعتبار فرمول (میلادی)")
	@com.fasterxml.jackson.annotation.JsonFormat(shape = com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd", timezone = "GMT+3:30")
	private Date startDate;

	@Schema(description = "تاریخ پایان اعتبار فرمول (میلادی) - اختیاری")
	@com.fasterxml.jackson.annotation.JsonFormat(shape = com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd", timezone = "GMT+3:30")
	private Date endDate;

	private Date createdDate;
	private Date lastModifiedDate;
	private String createdBy;
	private String lastModifiedBy;
}
