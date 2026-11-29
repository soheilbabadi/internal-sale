package com.nicico.internal.sales.remittance.dto;

import io.swagger.annotations.ApiModel;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.io.Serial;
import java.io.Serializable;
import java.util.Date;

@AllArgsConstructor
@NoArgsConstructor
@Data
public class SettlementExtractDto implements Serializable {
	@Serial
	private static final long serialVersionUID = 7392018465582304917L;

	@Schema(description = "شناسه", name = "id", example = "1")
	private Long id;

	@Schema(description = "شماره جزئیات قرارداد", name = "contractDetailNo", example = "123456")
	private Long contractDetailNo;

	@Schema(description = "شماره قرارداد", name = "contractNo", example = "987654")
	private Long contractNo;

	@Schema(description = "آیا لغو شده است؟", name = "isCanceled", example = "false")
	private boolean isCanceled;

	@Schema(description = "جریمه تاخیر در تحویل", name = "isDelayPenalty", example = "false")
	private boolean isDelayPenalty;

	@Schema(description = "کد پرداخت", name = "paymentCode", example = "PC123456")
	private String paymentCode;

	@Schema(description = "تاریخ تسویه", name = "settlementDate", example = "1404/01/01")
	private String settlementDate;

	@Schema(description = "نوع تسویه", name = "settlementType", example = "نقدی")
	private String settlementType;

	@Schema(description = "گزینه‌های تسویه", name = "clobOptions")
	private String clobOptions;

	@Schema(description = "تاریخ پاسخ", name = "responseDate", example = "2027-10-01T00:00:00Z")
	private Date responseDate;

	@Schema(description = "متن پیام", name = "messageText")
	private String messageText;

	@Schema(description = "توضیح", name = "comment")
	private String comment;

	@EqualsAndHashCode(callSuper = true)
	@AllArgsConstructor
	@Data
	@ApiModel("SettlementDto.Info")
	public static class Info extends SettlementExtractDto {
		@Serial
		private static final long serialVersionUID = 7392018465582304917L;

		@Schema(description = "تاریخ ایجاد", name = "createdDate", example = "2027-10-01T00:00:00Z")
		private Date createdDate;

		@Schema(description = "تاریخ آخرین ویرایش", name = "lastModifiedDate", example = "2027-10-01T00:00:00Z")
		private Date lastModifiedDate;

		@Schema(description = "ایجاد شده توسط", name = "createdBy", example = "admin")
		private String createdBy;

		@Schema(description = "آخرین ویرایش توسط", name = "lastModifiedBy", example = "admin")
		private String lastModifiedBy;
	}

	@EqualsAndHashCode(callSuper = true)
	@Data
	@ApiModel("SettlementDto.Create")
	public static class Create extends SettlementExtractDto {
		@Serial
		private static final long serialVersionUID = 7392018465582304917L;
	}
}