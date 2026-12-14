package com.nicico.internal.sales.customer.dto;

import io.swagger.annotations.ApiModel;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.validation.constraints.Email;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import java.util.Date;

@Data
@NoArgsConstructor
public class CustomerDTO {

	@Schema(description = "شناسه مشتری", example = "1")
	private Long id;

	@NotBlank(message = "نام مشتری الزامی است")
	@Size(max = 100, message = "نام مشتری نمی تواند بیشتر از ۱۰۰ کاراکتر باشد")
	@Schema(description = "نام مشتری", example = "شرکت نمونه", required = true)
	private String name;

	@Schema(description = "نام انگلیسی مشتری", example = "Sample Co")
	private String nameEn;

	@NotBlank(message = "کد ملی/شناسه ملی الزامی است")
	@Pattern(regexp = "^\\d{12}$", message = "کد ملی/شناسه ملی باید ۱۲ رقم باشد")
	@Size(max = 15, message = "کد ملی/شناسه ملی نمی تواند بیشتر از ۱۵ کاراکتر باشد")
	@Schema(description = "کد ملی/شناسه ملی", example = "123456789012", required = true)
	private String nationalCode;

	@Schema(description = "کد مشتری در PMS", example = "PMS-123")
	private String pmsCustomerCode;

	@Schema(description = "شناسه مشتری در سامانه بورس کالا", example = "1001")
	private Long imeCustomerId;

	@NotBlank(message = "شماره تلفن الزامی است")
	@Pattern(regexp = "^\\d{8,11}$", message = "شماره تلفن باید فقط شامل رقم و بین ۸ تا ۱۱ رقم باشد")
	@Schema(description = "شماره تلفن", example = "02112345678", required = true)
	private String phone;


	@Size(max = 50, message = "کد اقتصادی نمی تواند بیشتر از ۵۰ کاراکتر باشد")
	@Schema(description = "کد اقتصادی", example = "411111111111", required = true)
	private String economicCode;

	@NotBlank(message = "شماره ثبت الزامی است")
	@Size(max = 50, message = "شماره ثبت نمی تواند بیشتر از ۵۰ کاراکتر باشد")
	@Schema(description = "شماره ثبت", example = "123456", required = true)
	private String registerNumber;

	@NotBlank(message = "کد پستی الزامی است")
	@Pattern(regexp = "^\\d{10}$", message = "کد پستی باید ده رقم باشد")
	@Size(max = 10, message = "کد پستی باید ده رقم باشد")
	@Schema(description = "کد پستی", example = "1234567890", required = true)
	private String postCode;

	@NotBlank(message = "آدرس الزامی است")
	@Size(max = 4000, message = "آدرس نمی تواند بیشتر از ۴۰۰۰ کاراکتر باشد")
	@Schema(description = "آدرس", example = "تهران، خیابان ولیعصر", required = true)
	private String address;

	@NotBlank(message = "ایمیل الزامی است")
	@Email(message = "ایمیل معتبر نیست")
	@Size(max = 100, message = "ایمیل نمی تواند بیشتر از ۱۰۰ کاراکتر باشد")
	@Schema(description = "ایمیل", example = "test@example.com", required = true)
	private String email;

	@NotBlank(message = "شماره موبایل الزامی است")
	@Pattern(regexp = "^09\\d{9}$", message = "شماره موبایل باید با ۰۹ شروع شده و ۱۱ رقم باشد")
	@Size(max = 11, message = "شماره موبایل باید با ۰۹ شروع شده و ۱۱ رقم باشد")
	@Schema(description = "موبایل", example = "09123456789", required = true)
	private String mobile;

	@Schema(description = "نام مسئول", example = "محمدرضا")
	private String coordinator;

	@Schema(description = "نام مدیر عامل", example = "علی رضایی")
	private String ceoName;

	@Schema(description = "شماره تماس مدیر عامل", example = "09120000000")
	private String ceoPhone;

	@Schema(description = "کد نقش تاجر", example = "TRD-01")
	private String tradeRoleCode;

	@Schema(description = "کد تفصیلی")
	private String nosaCode;

	@Data
	@NoArgsConstructor
	@ApiModel("CustomerDTO.Create")
	public static class Create extends CustomerDTO {
	}

	@Data
	@NoArgsConstructor
	@ApiModel("CustomerDTO.Info")
	public static class Info extends CustomerDTO {
		private Date createdDate;
		private Date lastModifiedDate;
		private String createdBy;
		private String lastModifiedBy;
		private String comment;
	}
}