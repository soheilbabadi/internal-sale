-- =====================================================================
-- Fix proformaGoodItem id=3818 (detail 4794, performaNo '140502148',
-- master 3932) where creditAmount was wrongly inflated by the extra
-- bill percent (5%):
--
--   wrong: creditQuantity 64000 x 1.05 = 67200-ish split -> creditAmount
--          2269010956800 (= 2160962816000 x 1.05)
--
-- Correct values (extra factor removed, percent stays 5 on the detail):
--   cashAmount      = 16000 x 31508999           = 504143984000
--   creditAmount    = 64000 x 33765044           = 2160962816000
--   totalAmount     = cashAmount + creditAmount  = 2665106800000
--   vatCashAmount   = totalAmount x 10% x 20%    =  50414398400
--   vatCreditAmount = creditAmount x 10%         = 216096281600
--   vatAmount       = vatCash + vatCredit        = 266510680000
--   finalAmount     = totalAmount + vatAmount    = 2931617480000
--   unitPrice/quantity/creditQuantity/percentages: unchanged
--
-- Detail 4794 (canonical formula, same as fix_extra_bill_percent.sql):
--   extraAmount = ROUND(totalAmount x 5/100)   = 133255340000
--   finalPrice  = totalAmount + extraAmount    = 2798362140000
--   gamCertificateCount = CEIL(finalPrice/1e6) = 2798363
--
-- Master 3932 rolled up from ACTIVE detail 4794 only
-- (detail 4793 is CANCELED and must be excluded).
-- =====================================================================

-- 1) Good item 3818
UPDATE T_INS_PERFORMA_GOOD_ITEM g
SET g.N_CASH_AMOUNT      = 504143984000,
    g.N_CREDIT_AMOUNT    = 2160962816000,
    g.N_TOTAL_AMOUNT     = 2665106800000,
    g.N_VAT_CASH_AMOUNT  = 50414398400,
    g.N_VAT_CREDIT_AMOUNT = 216096281600,
    g.N_VAT_AMOUNT       = 266510680000,
    g.N_FINAL_AMOUNT     = 2931617480000
WHERE g.ID = 3818;

-- 2) Detail 4794
UPDATE T_INS_PERFORMA_DETAIL d
SET d.N_TOTAL_AMOUNT      = 2665106800000,
    d.N_VAT_AMOUNT        = 266510680000,
    d.N_EXTRA_BILL_OF_PERCENT = 5,
    d.N_EXTRA_BILL_OF_AMOUNT  = 133255340000,
    d.N_FINAL_PRICE           = 2798362140000,
    d.N_GAM_CERTIFICATE_COUNT = 2798363
WHERE d.ID = 4794;

-- 3) Master 3932: roll up ACTIVE (non-CANCELED) details only
MERGE INTO T_INS_PERFORMA_MASTER m
USING (
    SELECT
        NVL(SUM(NVL(g.N_CASH_AMOUNT,   0)), 0) AS SUM_CASH,
        NVL(SUM(NVL(g.N_CREDIT_AMOUNT, 0)), 0) AS SUM_CREDIT,
        NVL(SUM(NVL(g.N_VAT_AMOUNT,    0)), 0) AS SUM_VAT,
        NVL(SUM(NVL(g.N_QUANTITY,      0)), 0) AS SUM_QTY,
        NVL(SUM(NVL(d.N_FINAL_PRICE,   0)), 0) AS SUM_FINAL
    FROM T_INS_PERFORMA_DETAIL d
    LEFT JOIN T_INS_PERFORMA_GOOD_ITEM g
           ON g.F_PERFORMA_DETAIL_ID = d.ID
    WHERE d.F_PERFORMA_MASTER_ID = 3932
      AND d.C_PROFORMA_REVERSAL_STATUS <> 'CANCELED'
) x
ON (m.ID = 3932)
WHEN MATCHED THEN UPDATE SET
    m.N_TOTAL_CASH_AMOUNT   = ROUND(x.SUM_CASH,   0),  -- 504143984000
    m.N_TOTAL_CREDIT_AMOUNT = ROUND(x.SUM_CREDIT, 0),  -- 2160962816000
    m.N_TOTAL_VAT_AMOUNT    = ROUND(x.SUM_VAT,    0),  -- 266510680000
    m.N_TOTAL_QUANTITY      = ROUND(x.SUM_QTY,    0),  -- 80000
    m.N_TOTAL_FINAL_AMOUNT  = ROUND(x.SUM_FINAL,  0);

UPDATE T_INS_PERFORMA_DETAIL SET C_PROFORMA_FILE_ID =NULL WHERE C_PROFORMA_ISSUE_TYPE IN('GAM_BONDS','EXTRA_BILL_OF_EXCHANGE')