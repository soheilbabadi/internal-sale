package com.nicico.internal.sales.pms.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.nicico.internal.sales.pms.enums.PMSExtraBillMarkEnum;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;

/**
 * DTO sent to the PMS system over RabbitMQ for EXTRA_BILL (برات/اوراق) documents.
 * Mirrors {@link PMSLcDTO} structure: outer class holds the shared fields,
 * {@link Create} adds credentials, {@link Update} adds the PMS id,
 * {@link Info} is the PMS response payload and the RabbitListener DTOs wrap
 * request/response for the queue round-trip.
 */
@AllArgsConstructor
@NoArgsConstructor
@Data
@SuperBuilder(builderMethodName = "lBuilder", buildMethodName = "lBuild")
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PMSExtraBillDTO {

	@NotBlank(message = "شناسه پيش فاکتور نمي تواند خالي باشد.")
	private String prefactorId;
	@NotBlank(message = "خريدار نمي تواند خالي باشد.")
	private String customerId;
	@NotBlank(message = "بانک گشايش کننده نمي تواند خالي باشد.")
	private String bankEXTRA_BILLId;
	@NotBlank(message = "بانک معامله کننده نمي تواند خالي باشد.")
	private String bankEXTRA_BILLMoamelehId;
	@NotNull(message = "محصول نمي تواند خالي باشد.")
	private Long goodsId;
	@NotBlank(message = "تاريخ صدور نمي تواند خالي باشد.")
	private String issueDate;
	@NotBlank(message = "تاريخ سررسيد نمي تواند خالي باشد.")
	private String expiryDate;
	@NotNull(message = "مقدار نمي تواند خالي باشد.")
	private BigDecimal amount;
	@NotNull(message = "مبلغ تضميني نمي تواند خالي باشد.")
	private BigDecimal price;
	@NotBlank(message = "شماره برات نمي تواند خالي باشد.")
	private String extraBillNumber;
	@NotNull(message = "نوع برات نمي تواند خالي باشد.")
	private Integer type;
	@NotNull(message = "وضعيت برات نمي تواند خالي باشد.")
	private Integer state;
	@NotNull(message = "مدل سند نمي تواند خالي باشد.")
	private PMSExtraBillMarkEnum mark;

	@EqualsAndHashCode(callSuper = true)
	@Data
	@AllArgsConstructor
	@NoArgsConstructor
	@SuperBuilder(builderMethodName = "lBuilder", buildMethodName = "lBuild")
	public static class Create extends PMSExtraBillDTO {
		@NotBlank
		private String user;
		@NotBlank
		private String pass;
		@NotNull(message = "نام کاربري خالی مجاز نیست")
		private String username;
	}

	@EqualsAndHashCode(callSuper = true)
	@Data
	@AllArgsConstructor
	@NoArgsConstructor
	@SuperBuilder(builderMethodName = "lBuilder", buildMethodName = "lBuild")
	public static class Update extends PMSExtraBillDTO.Create {
		@NotBlank
		private String id;
	}

	@EqualsAndHashCode(callSuper = true)
	@Data
	@AllArgsConstructor
	@NoArgsConstructor
	@SuperBuilder(builderMethodName = "lBuilder", buildMethodName = "lBuild")
	public static class Info extends PMSExtraBillDTO {
		@NotBlank
		private String id;
		private String user;
	}

	@Data
	@AllArgsConstructor
	@NoArgsConstructor
	@SuperBuilder(builderMethodName = "lBuilder", buildMethodName = "lBuild")
	public static class PerGoodItemResponse {
		private Long extraBillId;
		private Info pmsExtraBillInfo;
	}

	@Data
	@AllArgsConstructor
	@NoArgsConstructor
	@SuperBuilder(builderMethodName = "lBuilder", buildMethodName = "lBuild")
	public static class PMSResponse {
		private Long masterId;
		private List<PerGoodItemResponse> pmsExtraBillResponseList;
	}

	@Data
	@AllArgsConstructor
	@NoArgsConstructor
	public static class RabbitListenerRequestDTO {
		String url;
		Long id;
		Object request;
		String responseRoutingKey;
	}

	@Data
	@AllArgsConstructor
	@NoArgsConstructor
	public static class RabbitListenerResponseDTO {
		RabbitListenerRequestDTO request;
		Info response;
	}
}
