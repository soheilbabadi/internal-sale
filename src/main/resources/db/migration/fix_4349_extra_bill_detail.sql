-- =====================================================================
-- Fix script 2/3 — T_INS_PERFORMA_DETAIL
-- Master 4349 / contract 1405423790001 / detail 5238 (performa 140502550)
--
-- Source JSON: detailDtoList entry with id = 5238
--   totalAmount        (N_TOTAL_AMOUNT)            = 650227200000 (unchanged)
--   finalPrice         (N_FINAL_PRICE)             = 715249920000 (wrong)
--   extraBillOfPercent (N_EXTRA_BILL_OF_PERCENT)   = 0            (wrong)
--   extraBillOfAmount  (N_EXTRA_BILL_OF_AMOUNT)    = 0            (wrong)
--   proformaFileId     (C_PROFORMA_FILE_ID)        = bde222ec-3201-4d44-b18d-28a0d0a90327
--   proformaIssueType  (C_PROFORMA_ISSUE_TYPE)     = EXTRA_BILL_OF_EXCHANGE
--   reversalStatus     (C_PROFORMA_REVERSAL_STATUS)= EDITED
--
-- Correct percent = 5 (from sale condition column N_EXTRA_BILL_OF_EXCHANGE_PERCENT).
--
-- Code path (ExtraBillProformaIssueServiceImpl#calculateAndSetExtraAmount ->
-- #calculateExtraBillContext):
--   extraPercentRatio = 5 / 100                               = 0.05
--   finalPrice        = 650227200000 * (1 + 0.05)  scale 2    = 682738560000.00
--   extraAmount       = 682738560000 - 650227200000           = 32511360000.00
--
-- N_TOTAL_AMOUNT and N_VAT_AMOUNT (VAT is always computed on totalAmount only)
-- and N_CREDIT_PART are NOT affected by the extra-bill percent, so they stay as is.
-- Detail 5237 (CANCELED) must NOT be touched.
-- =====================================================================

UPDATE T_INS_PERFORMA_DETAIL
SET N_EXTRA_BILL_OF_PERCENT = 5,                 -- sale condition percent
    N_EXTRA_BILL_OF_AMOUNT  = 32511360000,       -- ROUND(650227200000 * 5 / 100, 2)
    N_FINAL_PRICE           = 682738560000,      -- 650227200000 + 32511360000
    C_PROFORMA_FILE_ID      = NULL               -- reset wrong proforma file
WHERE ID = 5238
  AND F_PERFORMA_MASTER_ID = 4349
  AND C_PERFORMA_NO = '140502550'
  AND C_PROFORMA_REVERSAL_STATUS = 'EDITED'      -- skip CANCELED details
  AND N_TOTAL_AMOUNT = 650227200000;             -- safety: expected base amount

COMMIT;