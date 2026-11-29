package com.nicico.internal.sales.remittance.model;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.Subselect;
import org.hibernate.envers.Audited;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import java.io.Serial;
import java.io.Serializable;
import java.util.Date;

import static org.hibernate.envers.RelationTargetAuditMode.NOT_AUDITED;

@AllArgsConstructor
@NoArgsConstructor
@Entity
@Immutable
@Data
@Audited(targetAuditMode = NOT_AUDITED)
@Subselect("""
		SELECT *,tis.CONTRACT_NO || LPAD(tis.CONTRACT_DETAIL_NO, 3, '0') AS C_CONTRACT_NO, FROM TBL_IME_SETTLEMENT tis where tis.IS_CANCELED=0
		""")
public class SettlementExtractModel implements Serializable {
	@Serial
	private static final long serialVersionUID = 4658129302745813920L;

	@Id
	@Column(name = "ID")
	private Long id;

	@Schema(description = "شماره جزئیات قرارداد", name = "contractDetailNo", example = "123456")
	@Column(name = "CONTRACT_DETAIL_NO")
	private Integer contractDetailNo;

	@Schema(description = "شماره قرارداد", name = "contractNo", example = "987654")
	@Column(name = "CONTRACT_NO")
	private Integer contractNo;

	@Schema(description = "آیا لغو شده است؟", name = "isCanceled", example = "false")
	@Column(name = "IS_CANCELED")
	private boolean isCanceled;

	@Schema(description = "جریمه تاخیر در تحویل", name = "isDelayPenalty", example = "false")
	@Column(name = "IS_DELAY_PENALTY")
	private boolean isDelayPenalty;

	@Schema(description = "کد پرداخت", name = "paymentCode", example = "PC123456")
	@Column(name = "PAYMENT_CODE", length = 100)
	private String paymentCode;

	@Schema(description = "تاریخ تسویه", name = "settlementDate", example = "1404/01/01")
	@Column(name = "SETTLEMENT_DATE", length = 10)
	private String settlementDate;

	@Schema(description = "نوع تسویه", name = "settlementType", example = "نقدی")
	@Column(name = "SETTLEMENT_TYPE", length = 100)
	private String settlementType;

	@Schema(description = "تاریخ ایجاد", name = "createdDate", example = "2027-10-01T00:00:00Z")
	@Column(name = "D_CREATED_DATE")
	private Date createdDate;

	@Schema(description = "تاریخ آخرین ویرایش", name = "lastModifiedDate", example = "2027-10-01T00:00:00Z")
	@Column(name = "D_LAST_MODIFIED_DATE")
	private Date lastModifiedDate;

	@Schema(description = "ایجاد شده توسط", name = "createdBy", example = "admin")
	@Column(name = "C_CREATED_BY", length = 250)
	private String createdBy;

	@Schema(description = "آخرین ویرایش توسط", name = "lastModifiedBy", example = "admin")
	@Column(name = "C_LAST_MODIFIED_BY", length = 250)
	private String lastModifiedBy;

	@Schema(description = "گزینه‌های تسویه", name = "clobOptions")
	@Column(name = "CLOB_OPTIONS")
	private String clobOptions;

	@Schema(description = "تاریخ پاسخ", name = "responseDate", example = "2027-10-01T00:00:00Z")
	@Column(name = "RESPONSE_DATE")
	private Date responseDate;

	@Schema(description = "متن پیام", name = "messageText")
	@Column(name = "MESSAGE_TEXT", length = 4000)
	private String messageText;



	@Schema(description = "شرح", name = "description")
	@Column(name = "DESCRIPTION", length = 4000)
	private String description;
}