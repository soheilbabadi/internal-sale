package com.nicico.internal.sales.trade.model;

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
import java.math.BigDecimal;

import static org.hibernate.envers.RelationTargetAuditMode.NOT_AUDITED;

@AllArgsConstructor
@NoArgsConstructor
@Entity
@Immutable
@Data
@Audited(targetAuditMode = NOT_AUDITED)
@Subselect("""
				SELECT DISTINCT tit.ID,
		                tit.BUYER_NAME,
		                tit.BUYER_NATIONAL_CODE,
		                tit.COMMODITY_CODE,
		                COALESCE(tig.SYMBOL, '-') AS COMMODITY_SYMBOL,
		                tig.PERSIAN_NAME AS C_NAME,
		                COALESCE(DBMS_LOB.SUBSTR(tio.DESCRIPTION, 4000, 1), 'بدون توضیحات') AS C_OFFER_DESCRIPTION,
		                COALESCE(tigb.N_CASH_PERCENTAGE, 0) AS N_CASH_PERCENTAGE,
		                COALESCE(100 - tigb.N_CASH_PERCENTAGE, 0) AS N_CREDIT_PERCENTAGE,
		                COALESCE(tigb.N_COMMISSION, 0) AS N_COMMISSION,
		                tit.CONTRACT_DATE,
		                tit.CONTRACT_NO || LPAD(tit.CONTRACT_DETAIL_NO, 3, '0') AS C_CONTRACT_NO,
		                tit.PAYMENT_CODE,
		                255 AS SETTLEMENT_TYPE,
		                COALESCE(tis.SETTLEMENT_TYPE, 'نامشخص') AS SETTLEMENT_TYPE_DESC,
		                tit.UNIT_COUNT * 1000 AS UNIT_COUNT,
		                tit.UNIT_PRICE,
		                tit.UNIT_PRICE * (1 + COALESCE(tigb.N_COMMISSION, 0)) AS CREDIT_UNIT_PRICE,
		                0.1 AS VAT_COEFFICIENT,
		                COALESCE(
		                        (100 - COALESCE(tigb.N_CASH_PERCENTAGE, 0)) / 100.0 *
		                        (tit.UNIT_COUNT * 1000) *
		                        ((COALESCE(tigb.N_COMMISSION, 0) + 100.0) / 100.0) *
		                        tit.UNIT_PRICE, 0
		                ) * 0.1 AS VAT_AMOUNT,
		                COALESCE(
		                        (100 - COALESCE(tigb.N_CASH_PERCENTAGE, 0)) / 100.0 *
		                        (tit.UNIT_COUNT * 1000) *
		                        ((COALESCE(tigb.N_COMMISSION, 0) + 100.0) / 100.0) *
		                        tit.UNIT_PRICE, 0
		                ) AS N_CREDIT_AMOUNT,
		                COALESCE(
		                        COALESCE(tigb.N_CASH_PERCENTAGE, 0) / 100.0 *
		                        (tit.UNIT_COUNT * 1000) * tit.UNIT_PRICE, 0
		                ) AS N_CASH_AMOUNT,
		                COALESCE(
		                        (100 - COALESCE(tigb.N_CASH_PERCENTAGE, 0)) / 100.0 *
		                        (tit.UNIT_COUNT * 1000) *
		                        ((COALESCE(tigb.N_COMMISSION, 0) + 100.0) / 100.0) *
		                        tit.UNIT_PRICE +
		                        (COALESCE(tigb.N_CASH_PERCENTAGE, 0) / 100.0 *
		                         (tit.UNIT_COUNT * 1000) * tit.UNIT_PRICE), 0
		                ) AS FINAL_AMOUNT,
		                COALESCE(tipm.C_WORKFLOW_APPROVE_STATUS, 'NOT_STARTED') AS PREINVOCE_STATUS,
		                'NOT_STARTED' AS LC_STATUS,
		                COALESCE(tipm.ID, 0) AS MASTER_ID
		
		FROM TBL_IME_TRADE tit
		         INNER JOIN TBL_IME_PS_COMMODITIES tig ON tit.COMMODITY_CODE = tig.ID
		         LEFT JOIN  T_INS_GOODS_BUCKET tigb  ON tigb.C_IME_COMMODITY_SYMBOL = tig.SYMBOL
		         LEFT JOIN TBL_IME_SETTLEMENT tis ON tis.PAYMENT_CODE = tit.PAYMENT_CODE  AND tis.CONTRACT_NO=tit.CONTRACT_NO AND tit.CONTRACT_DETAIL_NO=tis.CONTRACT_DETAIL_NO
		         LEFT JOIN T_INS_PERFORMA_MASTER tipm ON tit.ID = tipm.F_TRADE_ID
		         LEFT JOIN TBL_IME_PS_OFFERS tio     ON tit.OFFER_CODE = tio.ID
		WHERE tig.SYMBOL NOT IN ('SUACB', 'CCAAEX', 'SLG') AND tigb.D_EXPIRE_DATE IS NULL AND tit.CONTRACT_DATE> '1405/09/01' AND tit.CURRENCY_CODE=1
		    AND NOT EXISTS (
				      SELECT 1
				      FROM T_INS_PERFORMA_MASTER tipm_check
				      WHERE tipm_check.F_TRADE_ID = tit.ID
				        AND tipm_check.C_WORKFLOW_APPROVE_STATUS IN ('ACCEPTED', 'IN_PROGRESS')
				  )
		AND NOT EXISTS (
		      SELECT 1
		      FROM T_INS_PERFORMA_MASTER tipm_check
		      WHERE tipm_check.C_PAYMENT_CODE = tit.PAYMENT_CODE
		        AND tipm_check.C_WORKFLOW_APPROVE_STATUS IN ('ACCEPTED', 'IN_PROGRESS')
		  )
		AND NOT EXISTS (
		    SELECT 1 FROM TBL_IME_SETTLEMENT tis WHERE tis.PAYMENT_CODE = tit.PAYMENT_CODE AND tis.CONTRACT_NO=tit.CONTRACT_NO AND tit.CONTRACT_DETAIL_NO=tis.CONTRACT_DETAIL_NO
		      AND tis.SETTLEMENT_TYPE IN ('انفساخ', 'نقدی')
		)
		
		""")
public class TradeExtractStartProformaModel implements Serializable {

	@Serial
	private static final long serialVersionUID = 2725178981743094250L;
	@Id
	private Long id;
	@Column(name = "BUYER_NAME")
	private String buyerName;
	@Column(name = "BUYER_NATIONAL_CODE")
	private String buyerNationalCode;
	@Column(name = "COMMODITY_CODE")
	private Long commodityCode;
	@Column(name = "COMMODITY_SYMBOL")
	private String commoditySymbol;
	@Column(name = "C_NAME")
	private String commodityName;
	@Column(name = "N_CASH_PERCENTAGE")
	private BigDecimal cashPercentage;
	@Column(name = "N_CREDIT_PERCENTAGE")
	private BigDecimal creditPercentage;
	@Column(name = "N_COMMISSION")
	private Double commission;
	@Column(name = "CONTRACT_DATE")
	private String contractDate;
	@Column(name = "C_CONTRACT_NO")
	private String contractNo;
	@Column(name = "PAYMENT_CODE")
	private String paymentCode;
	@Column(name = "SETTLEMENT_TYPE")
	private Integer settlementType;
	@Column(name = "SETTLEMENT_TYPE_DESC")
	private String settlementTypeDesc;
	@Column(name = "UNIT_COUNT")
	private Integer unitCount;
	@Column(name = "UNIT_PRICE")
	private Double unitPrice;
	@Column(name = "CREDIT_UNIT_PRICE")
	private Double creditUnitPrice;
	@Column(name = "VAT_COEFFICIENT")
	private Double vatCoefficient;
	@Column(name = "VAT_AMOUNT")
	private Double vatAmount;
	@Column(name = "N_CREDIT_AMOUNT")
	private Double creditAmount;
	@Column(name = "N_CASH_AMOUNT")
	private Double cashAmount;
	@Column(name = "FINAL_AMOUNT")
	private Double finalAmount;
	@Column(name = "PREINVOCE_STATUS")
	private String preInvoiceStatus;
	@Column(name = "LC_STATUS")
	private String lcStatus;
	@Column(name = "MASTER_ID")
	private Long masterId;
	@Column(name = "C_OFFER_DESCRIPTION")
	private String offerDescription;
}
