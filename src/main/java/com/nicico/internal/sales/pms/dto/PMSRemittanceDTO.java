package com.nicico.internal.sales.pms.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.nicico.internal.sales.pms.enums.HavStatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import lombok.experimental.Accessors;
import lombok.experimental.SuperBuilder;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import java.math.BigDecimal;

/**
 * بدنهٔ پیام حواله که به پی‌ام‌اس ارسال می‌شود.
 * ستون‌هایی که در کامنت هر فیلد آمده، مربوط به ویو
 * PMS.HAVALEH_FG@DBL_DS2_COPLINK
 * در دیتابیس پی‌ام‌اس است؛ همان ویویی که مدل
 * PmsRemmitanceModel
 * روی آن ساخته شده و پاسخ پی‌ام‌اس از همان خوانده می‌شود.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Accessors(chain = true)
@SuperBuilder(builderMethodName = "builderr", buildMethodName = "buildd")
public class PMSRemittanceDTO {

	/**
	 * Without default Values
	 */

	// ستون HAV_KHARIDARID: شناسهٔ خریدار در پی‌ام‌اس، قالب 6-xxxx
	@JsonProperty("buyerId")
	@Schema(description = "خریدار")
	@NotBlank(message = "خريدار بايد انتخاب شود")
	private String pmsBuyerId;

	// ستون HAV_KALAID: شناسهٔ کالا در پی‌ام‌اس
	@JsonProperty("productId")
	@Schema(description = "کد کالا در لجستیک")
	@NotNull(message = "کالا بايد وارد شود.")
	private Long pmsGoodId;

	// ستون UNIT_KALA: شناسهٔ واحد بسته‌بندی کالا در پی‌ام‌اس
	@NotNull(message = "واحد بسته بندي بايد وارد شود.")
	@JsonProperty("productUnit")
	@Schema(description = "واحد بسته بندی")
	private Long pmsGoodUnit;

	// input data
	// ستون HAV_NAME: موضوع حواله
	@NotBlank(message = "موضوع بايد وارد شود.")
	@Schema(description = "موضوع حواله")
	private String name;
	// ستون HAV_DATE: تاریخ صدور حواله به شمسی
	@NotBlank(message = "تاريخ صدور حواله بايد وارد شود.")
	private String issueDate;
	// ستون HAV_MEGHDAR: مقدار حواله بر حسب کیلوگرم
	@NotNull(message = "مقدار بايد وارد شود.")
	private BigDecimal amount;

	@EqualsAndHashCode(callSuper = true)
	@Data
	@AllArgsConstructor
	@NoArgsConstructor
	@Accessors(chain = true)
	@SuperBuilder(builderMethodName = "builderr", buildMethodName = "buildd")
	public static class Nullables extends PMSRemittanceDTO {
		/**
		 * With default Values
		 */
		// ستون HAV_STCPROCCESS: کد فرایند حواله در پی‌ام‌اس (در داده‌های موجود همیشه 42)
		@NotNull(message = "نوع حواله نبايد خالي باشد.")
		@JsonProperty("processId")
		@Schema(description = "[{\"id\":\"281\",\"title\":\"فعال\"},{\"id\":\"282\",\"title\":\"غيرفعال\"}]"
				, defaultValue = "282")
		@Builder.Default
		private Integer processId = 42;
		// ستون HAV_STCHAVGROUP: گروه حواله در پی‌ام‌اس (مثلاً 1، 4، 481، 529)
		@NotNull(message = "گروه حواله بايد مشخص شود.")
		@JsonProperty("havalehGroupId")
		@Schema(description = "احتمالا گروه حواله پیش فرض 42")
		@Builder.Default
		private Integer stcProcess = 42;

		// ستون HAV_FOROSHANDEHID: شناسهٔ فروشنده در پی‌ام‌اس، پیش‌فرض شرکت ملی صنایع مس ایران
		@Schema(description = "فروشنده پیش فرض شرکت ملی صنایع مس ایران", defaultValue = "1-1060")
		@NotBlank(message = "فروشنده بايد انتخاب شود.")
		@Builder.Default
		private String sellerId = "1-1060";
		// ستون LOADID: شناسهٔ محل بارگیری در پی‌ام‌اس (1000 سرچشمه، 1021 خاتون‌آباد، 1540 میدوک، 1541 سونگون)
		@NotNull(message = "محل بارگيري بايد وارد شود.")
		@JsonProperty("loadId")
		@Schema(description = "محل بارگیری")
		@Builder.Default
		private Long loadId = 1000L; // PMSRemittanceLoadEnum

		// ستون HAV_FROM: شناسهٔ صادرکنندهٔ حواله در پی‌ام‌اس (1061 فروش داخلی)
		@NotNull(message = "صادر کننده حواله بايد وارد شود.")
		@Schema(description = "صادر کننده پیش فرض فروش داخلی", defaultValue = "1061")
		@JsonProperty("havalehFrom")
		@Builder.Default
		private Long from = 1061L;
		// ستون HAV_TO: شناسهٔ وارده یا گیرندهٔ حواله در پی‌ام‌اس (1040 اداره هماهنگی فروش)
		@NotNull(message = "حواله وارده بايد وارد شود.")
		@JsonProperty("havalehTo")
		@Schema(description = "وارده پیش فرض اداره هماهنگی فروش", defaultValue = "1040")
		@Builder.Default
		private Long to = 1040L;
		// ستون HAV_STATUS: وضعیت حواله در پی‌ام‌اس (241 تنظیم حواله، 242 تایید حواله، 262 خاتمه بارگیری و ...)
		@NotNull(message = "وضعيت حواله بايد وارد شود.")
		@JsonProperty("havalehStatus")
		@Builder.Default
		private HavStatusEnum remittanceStatus = HavStatusEnum.TANZIM_HAVALEH;
		/**
		 * Nullables
		 */
		// ستون UNLOADID: شناسهٔ محل تخلیه در پی‌ام‌اس
		private Integer unLoadId;
		// ستون HAV_DATE_ETEBAR: تاریخ اعتبار حواله به شمسی
		private String validUntil;
		// ستون HAV_ISFINAL: نهایی بودن حواله (0 خیر، 1 بله)
		private Boolean isFinal;

		// ستون HAV_KHARID_DATE: تاریخ خرید به شمسی
		private String buyDate;
		// ستون HAV_LASTPAYDATE: آخرین مهلت بارگیری به شمسی، سی روز از تاریخ ارسال
		private String lastPayDate;
		// ستون HAV_SHARH: شرح یا توضیحات حواله
		private String description;
		// ستون HAV_CONTRACTORID: شناسهٔ پیمانکار در پی‌ام‌اس، قالب 1-xxxx
		@Schema(description = "پیمان کار")
		private String contractorId;
		// ستون HAV_CODE: کد حواله در پی‌ام‌اس، قالب 6-xxxx (فقط در پاسخ پر می‌شود)
		private String code;
		// ستون HAV_STATUS: وضعیت حواله به صورت رشته (همان مقدار havalehStatus، در پاسخ پر می‌شود)
		private String status;
		// ستون HAV_PRICE: قیمت حواله
		private BigDecimal price;
		// ستون HAV_GHARADADNO: شمارهٔ قرارداد
		private String contractCode;
		// ستون HAV_GHARADADDESC: شرح قرارداد
		private String contractDescription;
		// ستون HAV_SANADCODE: کد سند
		private String sanadCode;
		// ستون HAV_DATEGHARARDAD: تاریخ قرارداد به شمسی
		private String contractDate;
		// ستون HAV_ETEBARGHARARDADDATE: تاریخ اعتبار قرارداد به شمسی
		private String contractValidDate;
		// ستون HAV_PAY_FESH_NO: شمارهٔ فیش پرداخت
		private String payFeshNumber;
		// ستون HAV_PAY_FESH_DATE: تاریخ فیش پرداخت
		private String payFeshDate;
		// ستون HAV_PAY_BANKCODE: کد بانک فیش پرداخت
		private Integer payBankCode;
		// ستون HAV_LD_FESH: فیش ال‌دی
		private String ldFesh;
		// ستون HAV_LD_FESH_DATE: تاریخ فیش ال‌دی
		private String ldFeshDate;
		// ستون HAV_LD_BANKCODE: کد بانک فیش ال‌دی
		private Integer ldBankCode;
		// ستون HAV_PD_BANKCODE: کد بانک فیش پی‌دی
		private Integer pdBankCode;
		// ستون HAV_PD_FESH_DATE: تاریخ فیش پی‌دی
		private String pdFeshDate;
		// ستون HAV_PD_FESH: فیش پی‌دی
		private String pdFesh;
		// ستون HAV_PAY_TYPE: نوع پرداخت (در داده‌های موجود همیشه خالی است)
		private String payType;
		// ستون HAV_PAMANKAR_KH: مقدار پیمانکار خارجی (در داده‌های موجود همیشه خالی است)
		private String paymankarKh;
		// ستون HAV_FINALDATE: تاریخ نهایی‌سازی حواله
		private String finalDate;
		// ستون HAV_FINAL_USER: کاربر نهایی‌کنندهٔ حواله
		private String finalUser;
		// ستون HAV_INVOICESTATE: وضعیت فاکتور (در داده‌های موجود همیشه خالی است)
		private Integer invoiceState;
		// ستون CUSTOMERIDMALI: شناسهٔ مالی مشتری
		private BigDecimal financeCustomerId;
		// ستون HAV_PERCENT_NAGHDI: درصد پرداخت نقدی
		private Integer cashPercent;
		// ستون HAV_PERCENT_ETEBARI: درصد پرداخت اعتباری
		private Integer creditPercent;
		// ستون HAV_GHEMAT_UNIT_NAGHDI: قیمت واحد نقدی
		private BigDecimal cashUnitPrice;
		// ستون HAV_GHEMAT_UNIT_ETEBARI: قیمت واحد اعتباری
		private BigDecimal creditUnitPrice;
		// ستون LCID: شناسهٔ اعتبار اسنادی در پی‌ام‌اس، قالب 1-xxxx
		private String lcId;
		// ستون PREFACTORID: شناسهٔ پیش‌فاکتور در پی‌ام‌اس، قالب 1-xxxx (نه شمارهٔ داخلی پیش‌فاکتور)
		private String prefactorId;
		// ستون HAV_PERCENT_ALAYANDE_NAGHDI: درصد آلایندهٔ نقدی
		private Integer pollutionCashPercent;
		// ستون HAV_PERCENT_ALAYANDE_ETEBARI: درصد آلایندهٔ اعتباری
		private Integer pollutionCreditPercent;
		// ستون HAV_PERCENT_MALYAT_NAGHDI: درصد مالیات نقدی
		private Integer taxCashPercent;
		// ستون HAV_PERCENT_MALYAT_ETEBARI: درصد مالیات اعتباری
		private Integer taxCreditPercent;
		// ستون KARGOZARID: شناسهٔ کارگزار در پی‌ام‌اس، قالب 6-xxxx
		private String brokerId;
		// ستون HAV_LOTNUMBER: شمارهٔ لات
		private String lotNumber;
	}

	@EqualsAndHashCode(callSuper = true)
	@Data
	@AllArgsConstructor
	@NoArgsConstructor
	@Accessors(chain = true)
	@SuperBuilder(builderMethodName = "builderr", buildMethodName = "buildd")
	public static class Create extends PMSRemittanceDTO.Nullables {
		// ستون CREATE_USER: کاربر ایجادکنندهٔ حواله در پی‌ام‌اس (در پاسخ به صورت GUID برمی‌گردد)
		@NotBlank(message = "نام کاربري خالی مجاز نیست")
		@ToString.Exclude
		private String user;
		// بدون ستون: رمز سرویس پی‌ام‌اس، فقط برای احراز هویت در درخواست است و ذخیره نمی‌شود
		@NotBlank(message = "رمز عبور خالی مجاز نیست")
		@ToString.Exclude
		private String pass;
		// بدون ستون معادل در این ویو: کاربر عامل داخلی که حواله را ثبت می‌کند
		@NotBlank(message = "مقدار خالی مجاز نیست")
		private String username;
	}

	@EqualsAndHashCode(callSuper = true)
	@Data
	@AllArgsConstructor
	@NoArgsConstructor
	@Accessors(chain = true)
	@SuperBuilder(builderMethodName = "builderr", buildMethodName = "buildd")
	public static class Update extends PMSRemittanceDTO.Create {
		// ستون HAV_CODE: کد حوالهٔ موجود در پی‌ام‌اس که باید بروزرسانی شود
		private String id;
		// بدون ستون: شمارهٔ نسخهٔ رکورد برای کنترل همزمانی
		private Integer version;
	}

	@EqualsAndHashCode(callSuper = true)
	@Data
	@NoArgsConstructor
	@Accessors(chain = true)
	@SuperBuilder(builderMethodName = "builderr", buildMethodName = "buildd")
	public static class Info extends PMSRemittanceDTO.Nullables {
		// ستون CREATE_USER: ایجادکنندهٔ رکورد
		@Schema(description = "ایجاد شده توسط")
		private String createdBy;
		// ستون LAST_UPDATE_USER: آخرین بروزرسانی‌کنندهٔ رکورد
		@Schema(description = "بروزرسانی شده توسط")
		private String updatedBy;
		// ستون CREATE_DATE: تاریخ ایجاد به شمسی
		@Schema(description = "تاریخ ایجاد")
		private String createdAt;
		// ستون LAST_UPDATE_DATE: تاریخ آخرین بروزرسانی به شمسی
		@Schema(description = "تاریخ بروزرسانی")
		private String updatedAt;
		// ستون LAST_UPDATE_TIME: ساعت آخرین بروزرسانی
		@Schema(description = "آخرین زمان بروزرسانی")
		private String lastUpdateTime;
		// ستون CREATE_TIME: ساعت ایجاد
		@Schema(description = "زمان ایجاد")
		private String createTime;
		// ستون HAV_RESERVE: فیلد رزرو
		@Schema(description = "رزرو")
		private String reserve;
	}

	// بدون ستون: ساختار داخلی پاسخ سرویس، نه بدنهٔ پی‌ام‌اس
	@Data
	@NoArgsConstructor
	@Accessors(chain = true)
	@SuperBuilder(builderMethodName = "builderr", buildMethodName = "buildd")
	public static class Response {
		private Long remittanceMasterId;
		private PMSRemittanceDTO.Info pmsRemittance;
	}

	// بدون ستون: پاکت پیام روی صف ربیت (آدرس، شناسهٔ داخلی حواله، بدنهٔ درخواست، کلید مسیر پاسخ)
	@Data
	@AllArgsConstructor
	@NoArgsConstructor
	public static class RabbitListenerRequestDTO {
		String url;
		Long id;
		Create request;
		String responseRoutingKey;
	}

	// بدون ستون: پاسخ پی‌ام‌اس روی صف ربیت
	@Data
	@AllArgsConstructor
	@NoArgsConstructor
	public static class RabbitListenerResponseDTO {
		RabbitListenerRequestDTO request;
		Info response;
	}
}
