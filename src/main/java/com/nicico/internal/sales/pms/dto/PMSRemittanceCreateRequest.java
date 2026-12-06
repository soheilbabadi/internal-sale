package com.nicico.internal.sales.pms.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PMSRemittanceCreateRequest {

	@Schema(description = "نام کاربر ثبت کننده در PMS")
	private String username;

	@Schema(description = "ارسال مجدد حتی اگر قبلاً به PMS ارسال شده باشد")
	private Boolean resend = Boolean.FALSE;
}