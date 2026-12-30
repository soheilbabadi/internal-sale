package com.nicico.internal.sales.remittance.model;

import com.nicico.internal.sales.proforma.enums.ProformaIssueType;
import com.nicico.internal.sales.proforma.enums.WorkflowApproveStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.Subselect;
import org.hibernate.envers.Audited;

import javax.persistence.*;
import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

import static org.hibernate.envers.RelationTargetAuditMode.NOT_AUDITED;

@AllArgsConstructor
@NoArgsConstructor
@Entity
@Immutable
@Data
@Audited(targetAuditMode = NOT_AUDITED)
@Subselect("""
		SELECT *
		FROM (
		    SELECT trade_rows.*,
		           ROW_NUMBER() OVER (
		               PARTITION BY trade_rows.ID
		               ORDER BY trade_rows.C_CONTRACT_DATE DESC NULLS LAST,
		                        trade_rows.N_PROFORMA_DETAIL_ID DESC,
		                        trade_rows.N_TRADE_ID DESC NULLS LAST,
		                        trade_rows.N_LC_ID DESC NULLS LAST,
		                        trade_rows.N_PROFORMA_MASTER_ID DESC
		           ) AS ROW_NUM
		    FROM (
		         SELECT DISTINCT
		          tipd.id,
		          tit.id                                                      AS N_TRADE_ID,
		          tipm.C_PAYMENT_CODE,
		          tipm.C_PROFORMA_ISSUE_TYPE,
		          tic.ID                                                      AS N_CUSTOMER_ID,
		          tipm.C_CUSTOMER_NAME                                        AS C_CUSTOMER_NAME,
		          tipgi.C_LOT_NUMBER                                          AS C_LOT_NUMBER,
		          tic.C_ECONOMIC_CODE                                         AS C_ECONOMIC_CODE,
		          tic.C_NATIONAL_CODE                                         AS C_NATIONAL_CODE,
		          tipm.N_GOOD_ID,
		          tipm.C_GOOD_NAME,
		          tipm.C_CONTRACT_DATE,
		          CASE WHEN tipgi.N_NET_QUANTITY > 0 THEN tipgi.N_NET_QUANTITY ELSE tipm.N_TOTAL_QUANTITY END AS N_TOTAL_QUANTITY,
		          tipm.C_OFFER_DESCRIPTION,
		          COALESCE(tirm.C_WORKFLOW_APPROVE_STATUS,'NOT_STARTED')      AS C_WORKFLOW_APPROVE_STATUS,
		          tit.CONTRACT_NO || LPAD(tit.CONTRACT_DETAIL_NO, 3, '0')     AS C_CONTRACT_NO,
		          tit.BUYER_BROKER_CODE                                       AS N_BUYER_BROKER_ID,
		                buyerBroker.PERSIAN_NAME                                    AS C_BUYER_BROKER_NAME,
		          tit.SELLER_BROKER_CODE                                      AS N_SELLER_BROKER_ID,
		          sellerBroker.PERSIAN_NAME                                   AS C_SELLER_BROKER_NAME,
		          tit.UNIT_COUNT * 1000                                       AS N_UNIT_COUNT,
		          tipgi.N_UNIT_PRICE_CASH                                     AS N_UNIT_PRICE,
		          tipm.N_CASH_PERCENTAGE,
		          100 - tipm.N_CASH_PERCENTAGE                                AS N_CREDIT_PERCENTAGE,
		          tipgi.N_UNIT_PRICE_CREDIT                                   AS N_CREDIT_UNIT_PRICE,
		          tipm.N_TOTAL_CREDIT_AMOUNT                                  AS N_CREDIT_AMOUNT,
		          tipm.N_TOTAL_CASH_AMOUNT                                    AS N_CASH_AMOUNT,
		          tipm.N_TOTAL_FINAL_AMOUNT                                   AS N_FINAL_AMOUNT,
		          tis.SETTLEMENT_TYPE                                         AS C_SETTLEMENT_TYPE,
		          tis.SETTLEMENT_TYPE                                         AS C_SETTLEMENT_TYPE_DESC,
		          tipm.ID                                                     AS N_PROFORMA_MASTER_ID,
		          tipd.C_PERFORMA_NO                                          AS C_PROFORMA_NO,
		          tipd.D_PERFORMA_DATE                                        AS D_PROFORMA_DATE,
		          tit.CONTRACT_TYPE_CODE                                      AS C_CONTRACT_TYPE_CODE,
		          tipct.DESCRIPTION                                           AS C_CONTRACT_TYPE_DESCRIPTION,
		          tis.SETTLEMENT_DATE,
		          tit.DELIVERY_DATE,
		          COALESCE(til.D_LC_EXPIRY_DATE,      TIMESTAMP '1970-01-01 00:00:00') AS D_LC_EXPIRY_DATE,
		          COALESCE(til.D_SETTLEMENT_DUE_DATE, TIMESTAMP '1970-01-01 00:00:00') AS D_SETTLEMENT_DUE_DATE,
		          COALESCE(til.N_ISSUER_BANK_ID,     0)                       AS N_ISSUER_BANK_ID,
		          COALESCE(til.C_ISSUER_BANK_NAME,   '-')                     AS C_ISSUER_BANK_NAME,
		          COALESCE(til.C_ISSUER_BANK_BRANCH_NAME, '-')                AS C_ISSUER_BANK_BRANCH_NAME,
		          COALESCE(til.C_ISSUER_BANK_CODE,   '-')                     AS C_ISSUER_BANK_CODE,
		          COALESCE(til.N_TRADING_BANK_ID,    0)                       AS N_TRADING_BANK_ID,
		          COALESCE(til.C_TRADING_BANK_TITLE, '-')                     AS C_TRADING_BANK_NAME,
		          COALESCE(til.C_TRADING_BRANCH_TITLE, '-')                   AS C_TRADING_BRANCH_NAME,
		          tipd.ID                                                     AS N_PROFORMA_DETAIL_ID,
		          til.ID                                                      AS N_LC_ID,
		          COALESCE(til.C_LC_NO,              '-')                     AS C_LC_NO,
		          COALESCE(til.D_LC_DATE,            TIMESTAMP '1970-01-01 00:00:00') AS D_LC_DATE,
		          tit.IS_DELAY_PENALTY
		      FROM TBL_IME_SETTLEMENT tis
		          INNER JOIN TBL_IME_TRADE tit
		              ON tis.PAYMENT_CODE = tit.PAYMENT_CODE
		             AND tis.SETTLEMENT_TYPE NOT IN ('انفساخ','نقدی')
		          INNER JOIN TBL_IME_PS_CONTRACT_TYPES tipct
		              ON tit.CONTRACT_TYPE_CODE = tipct.ID
		          INNER JOIN T_INS_CUSTOMER tic
		              ON tic.C_NATIONAL_CODE = tit.BUYER_NATIONAL_CODE
		          INNER JOIN TBL_IME_PS_BROKERS sellerBroker
		              ON sellerBroker.ID = tit.SELLER_BROKER_CODE
		          INNER JOIN TBL_IME_PS_BROKERS buyerBroker
		          		                    ON  buyerBroker.ID = tit.BUYER_BROKER_CODE
		
		          INNER JOIN T_INS_PERFORMA_MASTER tipm
		              ON tit.PAYMENT_CODE = tipm.C_PAYMENT_CODE
		             AND tipm.N_CONTRACT_NO = tit.CONTRACT_NO || LPAD(tit.CONTRACT_DETAIL_NO, 3, '0')
		             AND tipm.C_PROFORMA_ISSUE_TYPE IN ('LETTER_OF_CREDIT_OPENING','CASH_DEPOSIT_RECEIPT','GAM_BONDS','EXTRA_BILL_OF_EXCHANGE')
		             AND tipm.C_WORKFLOW_APPROVE_STATUS = 'ACCEPTED'
		          INNER JOIN T_INS_PERFORMA_DETAIL tipd                 ON tipm.ID = tipd.F_PERFORMA_MASTER_ID AND TIPD.C_PROFORMA_REVERSAL_STATUS IN ('NORMAL','EDITED')
		          INNER JOIN T_INS_PERFORMA_GOOD_ITEM tipgi                 ON tipd.ID = tipgi.F_PERFORMA_DETAIL_ID
		          INNER JOIN T_INS_LC til                 ON til.N_PROFORMA_DETAIL_ID = tipd.ID                AND til.C_WORKFLOW_APPROVE_STATUS = 'ACCEPTED'
		          LEFT JOIN T_INS_REMITTANCE_MASTER tirm                 ON tirm.N_PROFORMA_DETAIL_ID = tipd.ID AND tirm.C_WORKFLOW_APPROVE_STATUS != 'ACCEPTED'
		      WHERE NOT EXISTS (
		          SELECT 1
		          FROM T_INS_REMITTANCE_MASTER tirm_accepted
		          WHERE tirm_accepted.N_PROFORMA_DETAIL_ID = tipd.ID
		            AND tirm_accepted.C_WORKFLOW_APPROVE_STATUS = 'ACCEPTED'
		      )
		      UNION
		      SELECT DISTINCT 
		          tipd.id,
		          tit.id                                                      AS N_TRADE_ID,
		          tipm.C_PAYMENT_CODE,
		          tipm.C_PROFORMA_ISSUE_TYPE,
		          tic.ID                                                      AS N_CUSTOMER_ID,
		          tipm.C_CUSTOMER_NAME                                        AS C_CUSTOMER_NAME,
		          tipgi.C_LOT_NUMBER                                          AS C_LOT_NUMBER,
		          tic.C_ECONOMIC_CODE                                         AS C_ECONOMIC_CODE,
		          tic.C_NATIONAL_CODE                                         AS C_NATIONAL_CODE,
		          tipm.N_GOOD_ID,
		          tipm.C_GOOD_NAME,
		          tipm.C_CONTRACT_DATE,
		          CASE WHEN tipgi.N_NET_QUANTITY > 0 THEN tipgi.N_NET_QUANTITY ELSE tipm.N_TOTAL_QUANTITY END AS N_TOTAL_QUANTITY,
		          tipm.C_OFFER_DESCRIPTION,
		          COALESCE(tirm.C_WORKFLOW_APPROVE_STATUS,'NOT_STARTED')      AS C_WORKFLOW_APPROVE_STATUS,
		          tit.CONTRACT_NO || LPAD(tit.CONTRACT_DETAIL_NO, 3, '0')     AS C_CONTRACT_NO,
		          tit.BUYER_BROKER_CODE                                       AS N_BUYER_BROKER_ID,
		                buyerBroker.PERSIAN_NAME                                    AS C_BUYER_BROKER_NAME,
		          tit.SELLER_BROKER_CODE                                      AS N_SELLER_BROKER_ID,
		          sellerBroker.PERSIAN_NAME                                   AS C_SELLER_BROKER_NAME,
		          tit.UNIT_COUNT * 1000                                       AS N_UNIT_COUNT,
		          tipgi.N_UNIT_PRICE_CASH                                     AS N_UNIT_PRICE,
		          tipm.N_CASH_PERCENTAGE,
		          100 - tipm.N_CASH_PERCENTAGE                                AS N_CREDIT_PERCENTAGE,
		          tipgi.N_UNIT_PRICE_CREDIT                                   AS N_CREDIT_UNIT_PRICE,
		          tipm.N_TOTAL_CREDIT_AMOUNT                                  AS N_CREDIT_AMOUNT,
		          tipm.N_TOTAL_CASH_AMOUNT                                    AS N_CASH_AMOUNT,
		          tipm.N_TOTAL_FINAL_AMOUNT                                   AS N_FINAL_AMOUNT,
		          tit.SETTLEMENT_TYPE                                         AS C_SETTLEMENT_TYPE,
		          tis.SETTLEMENT_TYPE                                         AS C_SETTLEMENT_TYPE_DESC,
		          tipm.ID                                                     AS N_PROFORMA_MASTER_ID,
		          tipd.C_PERFORMA_NO                                          AS C_PROFORMA_NO,
		          tipd.D_PERFORMA_DATE                                        AS D_PROFORMA_DATE,
		          tit.CONTRACT_TYPE_CODE                                      AS C_CONTRACT_TYPE_CODE,
		          tipct.DESCRIPTION                                           AS C_CONTRACT_TYPE_DESCRIPTION,
		          tis.SETTLEMENT_DATE,
		          tit.DELIVERY_DATE,
		          TIMESTAMP '1970-01-01 00:00:00'                             AS D_LC_EXPIRY_DATE,
		          TIMESTAMP '1970-01-01 00:00:00'                             AS D_SETTLEMENT_DUE_DATE,
		          COALESCE(til.N_ISSUER_BANK_ID,    0)                        AS N_ISSUER_BANK_ID,
		          COALESCE(til.C_ISSUER_BANK_NAME,  '-')                      AS C_ISSUER_BANK_NAME,
		          COALESCE(tiib.C_BRANCH_NAME,      '-')                      AS C_ISSUER_BANK_BRANCH_NAME,
		          COALESCE(tiib.C_BANK_CODE,        '-')                      AS C_ISSUER_BANK_CODE,
		          COALESCE(til.N_AGENT_BANK_ID,     0)                        AS N_TRADING_BANK_ID,
		          COALESCE(til.C_AGENT_BANK_NAME,   '-')                      AS C_TRADING_BANK_NAME,
		          '-'                                                         AS C_TRADING_BRANCH_NAME,
		          tipd.ID                                                     AS N_PROFORMA_DETAIL_ID,
		          til.ID                                                      AS N_LC_ID,
		          COALESCE(til.C_SEPAM_CODE,        '-')                      AS C_LC_NO,
		          COALESCE(til.D_ISSUE_DATE,        TIMESTAMP '1970-01-01 00:00:00') AS D_LC_DATE,
		          tit.IS_DELAY_PENALTY
		      FROM TBL_IME_SETTLEMENT tis
		          INNER JOIN TBL_IME_TRADE tit
		              ON tis.PAYMENT_CODE = tit.PAYMENT_CODE
		             AND tis.SETTLEMENT_TYPE NOT IN ('انفساخ','نقدی')
		          INNER JOIN TBL_IME_PS_CONTRACT_TYPES tipct
		              ON tit.CONTRACT_TYPE_CODE = tipct.ID
		          INNER JOIN T_INS_CUSTOMER tic
		              ON tic.C_NATIONAL_CODE = tit.BUYER_NATIONAL_CODE
		          INNER JOIN TBL_IME_PS_BROKERS sellerBroker
		              ON sellerBroker.ID = tit.SELLER_BROKER_CODE
		          INNER JOIN TBL_IME_PS_BROKERS buyerBroker
		          		                    ON  buyerBroker.ID = tit.BUYER_BROKER_CODE
		
		          INNER JOIN T_INS_PERFORMA_MASTER tipm
		              ON tit.PAYMENT_CODE = tipm.C_PAYMENT_CODE
		             AND tipm.N_CONTRACT_NO = tit.CONTRACT_NO || LPAD(tit.CONTRACT_DETAIL_NO, 3, '0')
		             AND tipm.C_PROFORMA_ISSUE_TYPE IN ('LETTER_OF_CREDIT_OPENING','CASH_DEPOSIT_RECEIPT','GAM_BONDS','EXTRA_BILL_OF_EXCHANGE')         
		               AND tipm.C_WORKFLOW_APPROVE_STATUS = 'ACCEPTED'
		          INNER JOIN T_INS_PERFORMA_DETAIL tipd                 ON tipm.ID = tipd.F_PERFORMA_MASTER_ID AND TIPD.C_PROFORMA_REVERSAL_STATUS IN ('NORMAL','EDITED')
		          INNER JOIN T_INS_PERFORMA_GOOD_ITEM tipgi                 ON tipd.ID = tipgi.F_PERFORMA_DETAIL_ID
		          INNER JOIN T_INS_GAAM til                 ON til.F_PROFORMA_DETAIL_ID = tipd.ID                AND til.C_WORKFLOW_APPROVE_STATUS = 'ACCEPTED'
		          INNER JOIN T_INS_ISSUING_BANKS tiib                 ON tiib.ID = til.N_ISSUER_BANK_ID
		          LEFT JOIN T_INS_REMITTANCE_MASTER tirm ON tirm.N_PROFORMA_DETAIL_ID = tipd.ID AND tirm.C_WORKFLOW_APPROVE_STATUS != 'ACCEPTED'
		      WHERE NOT EXISTS (
		          SELECT 1
		          FROM T_INS_REMITTANCE_MASTER tirm_accepted
		          WHERE tirm_accepted.N_PROFORMA_DETAIL_ID = tipd.ID
		            AND tirm_accepted.C_WORKFLOW_APPROVE_STATUS = 'ACCEPTED'
		      )
		
		      UNION
		      SELECT DISTINCT
		          tipd.id,
		          tit.id                                                      AS N_TRADE_ID,
		          tipm.C_PAYMENT_CODE,
		          tipm.C_PROFORMA_ISSUE_TYPE,
		          tic.ID                                                      AS N_CUSTOMER_ID,
		          tipm.C_CUSTOMER_NAME                                        AS C_CUSTOMER_NAME,
		          tipgi.C_LOT_NUMBER                                          AS C_LOT_NUMBER,
		          tic.C_ECONOMIC_CODE                                         AS C_ECONOMIC_CODE,
		          tic.C_NATIONAL_CODE                                         AS C_NATIONAL_CODE,
		          tipm.N_GOOD_ID,
		          tipm.C_GOOD_NAME,
		          tipm.C_CONTRACT_DATE,
		          CASE WHEN tipgi.N_NET_QUANTITY > 0 THEN tipgi.N_NET_QUANTITY ELSE tipm.N_TOTAL_QUANTITY END AS N_TOTAL_QUANTITY,
		          tipm.C_OFFER_DESCRIPTION,
		          COALESCE(tirm.C_WORKFLOW_APPROVE_STATUS,'NOT_STARTED')      AS C_WORKFLOW_APPROVE_STATUS,
		          tit.CONTRACT_NO || LPAD(tit.CONTRACT_DETAIL_NO, 3, '0')     AS C_CONTRACT_NO,
		          tit.BUYER_BROKER_CODE                                       AS N_BUYER_BROKER_ID,
		                buyerBroker.PERSIAN_NAME                                    AS C_BUYER_BROKER_NAME,
		          tit.SELLER_BROKER_CODE                                      AS N_SELLER_BROKER_ID,
		          sellerBroker.PERSIAN_NAME                                   AS C_SELLER_BROKER_NAME,
		          tit.UNIT_COUNT * 1000                                       AS N_UNIT_COUNT,
		          tipgi.N_UNIT_PRICE_CASH                                     AS N_UNIT_PRICE,
		          tipm.N_CASH_PERCENTAGE,
		          100 - tipm.N_CASH_PERCENTAGE                                AS N_CREDIT_PERCENTAGE,
		          tipgi.N_UNIT_PRICE_CREDIT                                   AS N_CREDIT_UNIT_PRICE,
		          tipm.N_TOTAL_CREDIT_AMOUNT                                  AS N_CREDIT_AMOUNT,
		          tipm.N_TOTAL_CASH_AMOUNT                                    AS N_CASH_AMOUNT,
		          tipm.N_TOTAL_FINAL_AMOUNT                                   AS N_FINAL_AMOUNT,
		          tit.SETTLEMENT_TYPE                                         AS C_SETTLEMENT_TYPE,
		          tis.SETTLEMENT_TYPE                                         AS C_SETTLEMENT_TYPE_DESC,
		          tipm.ID                                                     AS N_PROFORMA_MASTER_ID,
		          tipd.C_PERFORMA_NO                                          AS C_PROFORMA_NO,
		          tipd.D_PERFORMA_DATE                                        AS D_PROFORMA_DATE,
		          tit.CONTRACT_TYPE_CODE                                      AS C_CONTRACT_TYPE_CODE,
		          tipct.DESCRIPTION                                           AS C_CONTRACT_TYPE_DESCRIPTION,
		          tis.SETTLEMENT_DATE,
		          tit.DELIVERY_DATE,
		          TIMESTAMP '1970-01-01 00:00:00'                             AS D_LC_EXPIRY_DATE,
		          TIMESTAMP '1970-01-01 00:00:00'                             AS D_SETTLEMENT_DUE_DATE,
		          COALESCE(til.N_ISSUER_BANK_ID,    0)                        AS N_ISSUER_BANK_ID,
		          COALESCE(til.C_ISSUER_BANK_NAME,  '-')                      AS C_ISSUER_BANK_NAME,
		          COALESCE(tiib.C_BRANCH_NAME,      '-')                      AS C_ISSUER_BANK_BRANCH_NAME,
		          COALESCE(tiib.C_BANK_CODE,        '-')                      AS C_ISSUER_BANK_CODE,
		          COALESCE(til.N_AGENT_BANK_ID,     0)                        AS N_TRADING_BANK_ID,
		          COALESCE(til.C_AGENT_BANK_NAME,   '-')                      AS C_TRADING_BANK_NAME,
		          '-'                                                         AS C_TRADING_BRANCH_NAME,
		          tipd.ID                                                     AS N_PROFORMA_DETAIL_ID,
		          til.ID                                                      AS N_LC_ID,
		          COALESCE(til.C_SEPAM_CODE,        '-')                      AS C_LC_NO,
		          COALESCE(til.D_ISSUE_DATE,        TIMESTAMP '1970-01-01 00:00:00') AS D_LC_DATE,
		          tit.IS_DELAY_PENALTY
		      FROM TBL_IME_SETTLEMENT tis
		          INNER JOIN TBL_IME_TRADE tit
		              ON tis.PAYMENT_CODE = tit.PAYMENT_CODE
		             AND tis.SETTLEMENT_TYPE NOT IN ('انفساخ','نقدی')
		          INNER JOIN TBL_IME_PS_CONTRACT_TYPES tipct
		              ON tit.CONTRACT_TYPE_CODE = tipct.ID
		          INNER JOIN T_INS_CUSTOMER tic
		              ON tic.C_NATIONAL_CODE = tit.BUYER_NATIONAL_CODE
		          INNER JOIN TBL_IME_PS_BROKERS sellerBroker
		              ON sellerBroker.ID = tit.SELLER_BROKER_CODE
		          INNER JOIN TBL_IME_PS_BROKERS buyerBroker
		          		                    ON  buyerBroker.ID = tit.BUYER_BROKER_CODE
		
		          INNER JOIN T_INS_PERFORMA_MASTER tipm
		              ON tit.PAYMENT_CODE = tipm.C_PAYMENT_CODE
		             AND tipm.N_CONTRACT_NO = tit.CONTRACT_NO || LPAD(tit.CONTRACT_DETAIL_NO, 3, '0')
		             AND tipm.C_PROFORMA_ISSUE_TYPE IN ('LETTER_OF_CREDIT_OPENING','CASH_DEPOSIT_RECEIPT','GAM_BONDS','EXTRA_BILL_OF_EXCHANGE')
		             AND tipm.C_WORKFLOW_APPROVE_STATUS = 'ACCEPTED'
		          INNER JOIN T_INS_PERFORMA_DETAIL tipd                 ON tipm.ID = tipd.F_PERFORMA_MASTER_ID AND TIPD.C_PROFORMA_REVERSAL_STATUS IN ('NORMAL','EDITED')
		
		          INNER JOIN T_INS_PERFORMA_GOOD_ITEM tipgi
		              ON tipd.ID = tipgi.F_PERFORMA_DETAIL_ID
		          INNER JOIN T_INS_EXTRA_BANK_BILL til
		              ON til.F_PROFORMA_DETAIL_ID = tipd.ID
		             AND til.C_WORKFLOW_APPROVE_STATUS = 'ACCEPTED'
		          INNER JOIN T_INS_ISSUING_BANKS tiib
		              ON tiib.ID = til.N_ISSUER_BANK_ID
		          LEFT JOIN T_INS_REMITTANCE_MASTER tirm                 ON tirm.N_PROFORMA_DETAIL_ID = tipd.ID                AND tirm.C_WORKFLOW_APPROVE_STATUS != 'ACCEPTED'
		      WHERE NOT EXISTS (
		          SELECT 1
		          FROM T_INS_REMITTANCE_MASTER tirm_accepted
		          WHERE tirm_accepted.N_PROFORMA_DETAIL_ID = tipd.ID
		            AND tirm_accepted.C_WORKFLOW_APPROVE_STATUS = 'ACCEPTED'
		      )
		
		      UNION
		
		      SELECT DISTINCT 
		          tipd.id,
		          tit.id                                                      AS N_TRADE_ID,
		          tipm.C_PAYMENT_CODE,
		          tipm.C_PROFORMA_ISSUE_TYPE,
		          tic.ID                                                      AS N_CUSTOMER_ID,
		          tipm.C_CUSTOMER_NAME                                        AS C_CUSTOMER_NAME,
		          tipgi.C_LOT_NUMBER                                          AS C_LOT_NUMBER,
		          tic.C_ECONOMIC_CODE                                         AS C_ECONOMIC_CODE,
		          tic.C_NATIONAL_CODE                                         AS C_NATIONAL_CODE,
		          tipm.N_GOOD_ID,
		          tipm.C_GOOD_NAME,
		          tipm.C_CONTRACT_DATE,
		          CASE WHEN tipgi.N_NET_QUANTITY > 0 THEN tipgi.N_NET_QUANTITY ELSE tipm.N_TOTAL_QUANTITY END AS N_TOTAL_QUANTITY,
		          tipm.C_OFFER_DESCRIPTION,
		          COALESCE(tirm.C_WORKFLOW_APPROVE_STATUS,'NOT_STARTED')      AS C_WORKFLOW_APPROVE_STATUS,
		          tit.CONTRACT_NO || LPAD(tit.CONTRACT_DETAIL_NO, 3, '0')     AS C_CONTRACT_NO,
		          tit.BUYER_BROKER_CODE                                       AS N_BUYER_BROKER_ID,
		                buyerBroker.PERSIAN_NAME                                    AS C_BUYER_BROKER_NAME,
		          tit.SELLER_BROKER_CODE                                      AS N_SELLER_BROKER_ID,
		          sellerBroker.PERSIAN_NAME                                   AS C_SELLER_BROKER_NAME,
		          tit.UNIT_COUNT * 1000                                       AS N_UNIT_COUNT,
		          tipgi.N_UNIT_PRICE_CASH                                     AS N_UNIT_PRICE,
		          tipm.N_CASH_PERCENTAGE,
		          100 - tipm.N_CASH_PERCENTAGE                                AS N_CREDIT_PERCENTAGE,
		          tipgi.N_UNIT_PRICE_CREDIT                                   AS N_CREDIT_UNIT_PRICE,
		          tipm.N_TOTAL_CREDIT_AMOUNT                                  AS N_CREDIT_AMOUNT,
		          tipm.N_TOTAL_CASH_AMOUNT                                    AS N_CASH_AMOUNT,
		          tipm.N_TOTAL_FINAL_AMOUNT                                   AS N_FINAL_AMOUNT,
		          tit.SETTLEMENT_TYPE                                         AS C_SETTLEMENT_TYPE,
		          tis.SETTLEMENT_TYPE                                         AS C_SETTLEMENT_TYPE_DESC,
		          tipm.ID                                                     AS N_PROFORMA_MASTER_ID,
		          tipd.C_PERFORMA_NO                                          AS C_PROFORMA_NO,
		          tipd.D_PERFORMA_DATE                                        AS D_PROFORMA_DATE,
		          tit.CONTRACT_TYPE_CODE                                      AS C_CONTRACT_TYPE_CODE,
		          tipct.DESCRIPTION                                           AS C_CONTRACT_TYPE_DESCRIPTION,
		          tis.SETTLEMENT_DATE,
		          tit.DELIVERY_DATE,
		          TIMESTAMP '1970-01-01 00:00:00'                             AS D_LC_EXPIRY_DATE,
		          TIMESTAMP '1970-01-01 00:00:00'                             AS D_SETTLEMENT_DUE_DATE,
		          0                                                           AS N_ISSUER_BANK_ID,
		          '-'                                                         AS C_ISSUER_BANK_NAME,
		          '-'                                                         AS C_ISSUER_BANK_BRANCH_NAME,
		          '-'                                                         AS C_ISSUER_BANK_CODE,
		          0                                                           AS N_TRADING_BANK_ID,
		          '-'                                                         AS C_TRADING_BANK_NAME,
		          '-'                                                         AS C_TRADING_BRANCH_NAME,
		          tipd.ID                                                     AS N_PROFORMA_DETAIL_ID,
		          til.ID                                                      AS N_LC_ID,
		          '-'                                                         AS C_LC_NO,
		          COALESCE(til.D_ISSUE_DATE, TIMESTAMP '1970-01-01 00:00:00') AS D_LC_DATE,
		          tit.IS_DELAY_PENALTY
		      FROM TBL_IME_SETTLEMENT tis
		          INNER JOIN TBL_IME_TRADE tit
		              ON tis.PAYMENT_CODE = tit.PAYMENT_CODE
		             AND tis.SETTLEMENT_TYPE NOT IN ('انفساخ','نقدی')
		          INNER JOIN TBL_IME_PS_CONTRACT_TYPES tipct
		              ON tit.CONTRACT_TYPE_CODE = tipct.ID
		          INNER JOIN T_INS_CUSTOMER tic
		              ON tic.C_NATIONAL_CODE = tit.BUYER_NATIONAL_CODE
		          INNER JOIN TBL_IME_PS_BROKERS sellerBroker
		              ON sellerBroker.ID = tit.SELLER_BROKER_CODE
		          INNER JOIN TBL_IME_PS_BROKERS buyerBroker
		          		                    ON  buyerBroker.ID = tit.BUYER_BROKER_CODE
		
		          INNER JOIN T_INS_PERFORMA_MASTER tipm
		              ON tit.PAYMENT_CODE = tipm.C_PAYMENT_CODE
		             AND tipm.N_CONTRACT_NO = tit.CONTRACT_NO || LPAD(tit.CONTRACT_DETAIL_NO, 3, '0')
		             AND tipm.C_PROFORMA_ISSUE_TYPE IN ('LETTER_OF_CREDIT_OPENING','CASH_DEPOSIT_RECEIPT','GAM_BONDS','EXTRA_BILL_OF_EXCHANGE')
		             AND tipm.C_WORKFLOW_APPROVE_STATUS = 'ACCEPTED'
		          INNER JOIN T_INS_PERFORMA_DETAIL tipd   ON tipm.ID = tipd.F_PERFORMA_MASTER_ID AND TIPD.C_PROFORMA_REVERSAL_STATUS IN ('NORMAL','EDITED')
		          INNER JOIN T_INS_PERFORMA_GOOD_ITEM tipgi
		              ON tipd.ID = tipgi.F_PERFORMA_DETAIL_ID
		          INNER JOIN T_INS_CASH_DEPOSIT til
		              ON til.F_PROFORMA_DETAIL_ID = tipd.ID
		          LEFT JOIN T_INS_REMITTANCE_MASTER tirm  ON tirm.N_PROFORMA_DETAIL_ID = tipd.ID AND tirm.C_WORKFLOW_APPROVE_STATUS != 'ACCEPTED'
		      WHERE NOT EXISTS (
		          SELECT 1
		          FROM T_INS_REMITTANCE_MASTER tirm_accepted
		          WHERE tirm_accepted.N_PROFORMA_DETAIL_ID = tipd.ID
		            AND tirm_accepted.C_WORKFLOW_APPROVE_STATUS = 'ACCEPTED'
		      )
		    ) trade_rows
		)
		WHERE ROW_NUM = 1
		""")
public class RemittanceProformaDataProviderModel implements Serializable {

	@Serial
	private static final long serialVersionUID = 788276480203056653L;

	@Id
	@Column(name = "ID")
	private Long id;
	@Column(name = "N_TRADE_ID")
	private Long tradeId;


	@Column(name = "C_PAYMENT_CODE")
	private String paymentCode;

	@Schema(description = "شناسه مشتری", name = "customerId", example = "12345")
	@Column(name = "N_CUSTOMER_ID")
	private long customerId;

	@Schema(description = "نام مشتری", name = "customerName", example = "شرکت نمونه")
	@Column(name = "C_CUSTOMER_NAME", length = 200)
	private String customerName;

	@Schema(description = "کد اقتصادی", name = "economicCode", example = "1234567890")
	@Column(name = "C_ECONOMIC_CODE", length = 50)
	private String economicCode;

	@Schema(description = "شناسه ملی", name = "nationalCode", example = "0012345678")
	@Column(name = "C_NATIONAL_CODE", length = 15)
	private String nationalCode;

	@Column(name = "N_GOOD_ID")
	private long goodId;

	@Column(name = "C_GOOD_NAME", length = 200)
	private String goodName;

	@Column(name = "C_CONTRACT_DATE")
	private String contractDate;

	@Column(name = "C_CONTRACT_NO", length = 50)
	private String contractNo;

	@Column(name = "N_BUYER_BROKER_ID")
	private Long buyerBrokerId;

	@Column(name = "C_BUYER_BROKER_NAME", length = 200)
	private String buyerBrokerName;

	@Column(name = "N_SELLER_BROKER_ID")
	private Long sellerBrokerId;

	@Column(name = "C_SELLER_BROKER_NAME", length = 200)
	private String sellerBrokerName;


	@Schema(name = "unitCount", description = "مقدار قرارداد", example = "100")
	@Column(name = "N_UNIT_COUNT")
	private Integer unitCount;


	@Column(name = "N_UNIT_PRICE")
	private Double unitPrice;

	@Schema(description = "درصد نقدی", name = "cashPercentage")
	@Column(name = "N_CASH_PERCENTAGE")
	private BigDecimal cashPercentage;

	@Schema(description = "درصد اعتباری", name = "creditPercentage")
	@Column(name = "N_CREDIT_PERCENTAGE")
	private BigDecimal creditPercentage;

	@Schema(description = "قیمت واحد اعتباری", name = "creditUnitPrice")
	@Column(name = "N_CREDIT_UNIT_PRICE")
	private BigDecimal creditUnitPrice;

	@Schema(description = "مبلغ اعتباری", name = "creditAmount")
	@Column(name = "N_CREDIT_AMOUNT")
	private BigDecimal creditAmount;

	@Schema(description = "مبلغ نقدی", name = "cashAmount")
	@Column(name = "N_CASH_AMOUNT")
	private BigDecimal cashAmount;

	@Schema(description = "مبلغ نهایی", name = "finalAmount")
	@Column(name = "N_FINAL_AMOUNT")
	private BigDecimal finalAmount;

	@Column(name = "C_SETTLEMENT_TYPE")
	private String settlementType;

	@Column(name = "C_SETTLEMENT_TYPE_DESC")
	private String settlementTypeDesc;

	@Column(name = "N_PROFORMA_MASTER_ID")
	private long proformaMasterId;

	@Enumerated(EnumType.STRING)
	@Column(name = "C_PROFORMA_ISSUE_TYPE")
	private ProformaIssueType proformaIssueType;

	@Column(name = "C_PROFORMA_NO", length = 50)
	private String proformaNo;

	@Column(name = "D_PROFORMA_DATE")
	private Date proformaDate;

	@Column(name = "C_CONTRACT_TYPE_CODE")
	private String contractTypeCode;

	@Column(name = "C_CONTRACT_TYPE_DESCRIPTION")
	private String contractTypeDescription;

	@Column(name = "SETTLEMENT_DATE")
	private String settlementDate;

	@Column(name = "DELIVERY_DATE")
	private String deliveryDate;

	@Schema(description = "تاریخ انقضای اعتبار اسنادی", name = "lcExpiryDate", example = "2027-10-01T00:00:00Z")
	@Column(name = "D_LC_EXPIRY_DATE")
	private Date lcExpiryDate;

	@Schema(description = "تاریخ سررسید پرداخت وجه اعتبار اسنادی", name = "settlementDueDate", example = "2027-10-01T00:00:00Z")
	@Column(name = "D_SETTLEMENT_DUE_DATE")
	private Date settlementDueDate;

	@Column(name = "N_ISSUER_BANK_ID")
	@Schema(name = "شناسه بانک گشایش اعتبار اسنادی")
	private Long issuerBankId;

	@Column(name = "C_ISSUER_BANK_NAME", length = 200)
	@Schema(name = "نام بانک گشایش اعتبار اسنادی")
	private String issuerBankName;

	@Column(name = "C_ISSUER_BANK_BRANCH_NAME", length = 200)
	@Schema(name = "نام شعبه بانک گشایش اعتبار اسنادی")
	private String issuerBankBranchName;

	@Column(name = "C_ISSUER_BANK_CODE", length = 200)
	@Schema(name = "کد شعبه بانک گشایش اعتبار اسنادی")
	private String issuerBankBranchCode;

	@Column(name = "N_TRADING_BANK_ID")
	@Schema(name = "شناسه بانک معامله کننده")
	private Long tradingBankId;

	@Column(name = "C_TRADING_BANK_NAME", length = 200)
	@Schema(name = "نام بانک معامله کننده")
	private String tradingBankName;

	@Column(name = "C_TRADING_BRANCH_NAME", length = 200)
	@Schema(name = "نام شعبه بانک معامله کننده")
	private String tradingBankBranchName;

	@Column(name = "N_PROFORMA_DETAIL_ID")
	private long proformaDetailId;

	@Column(name = "N_LC_ID")
	private Long lcId;

	@Schema(description = "شماره اعتبار اسنادی", name = "lcNo", example = "LC123456789")
	@Column(name = "C_LC_NO")
	private String lcNo;

	@Schema(description = "تاریخ گشایش اعتبار اسنادی", name = "lcDate", example = "2027-10-01T00:00:00Z")
	@Column(name = "D_LC_DATE")
	private Date lcDate;

	@Schema(description = "وضعیت جریمه تاخیر تسویه", name = "isDelayPenalty", example = "1")
	@Column(name = "IS_DELAY_PENALTY")
	private Boolean isDelayPenalty;

	@Enumerated(EnumType.STRING)
	@Column(name = "C_WORKFLOW_APPROVE_STATUS", length = 100)
	private WorkflowApproveStatus workflowApproveStatus;

	@Schema(description = "مقدار کل")
	@Column(name = "N_TOTAL_QUANTITY")
	private BigDecimal totalQuantity;

	@Schema(description = "متن آگهی عرضه", name = "offerDescription", example = "کیفیت عالی")
	@Column(name = "C_OFFER_DESCRIPTION")
	private String offerDescription;

	@Schema(description = "شماره لات")
	@Column(name = "C_LOT_NUMBER")
	private String lotNumber;
}