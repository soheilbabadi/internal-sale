-- =====================================================================
-- Fix script 2/3 — T_INS_PERFORMA_DETAIL
-- Master 4393 / contract 1405423825001 / detail 5285 (performa 140502590)
--
-- Source JSON: detailDtoList entry with id = 5285
--   totalAmount        (N_TOTAL_AMOUNT)            = 642170736000 (unchanged)
--   finalPrice         (N_FINAL_PRICE)             = 706387809600 (wrong)
--   extraBillOfPercent (N_EXTRA_BILL_OF_PERCENT)   = 0            (wrong)
--   extraBillOfAmount  (N_EXTRA_BILL_OF_AMOUNT)    = 0            (wrong)
--   proformaFileId     (C_PROFORMA_FILE_ID)        = 4d2a77ed-797b-4add-afc3-72477540f5b5
--   proformaIssueType  (C_PROFORMA_ISSUE_TYPE)     = EXTRA_BILL_OF_EXCHANGE
--   reversalStatus     (C_PROFORMA_REVERSAL_STATUS)= EDITED
--
-- Correct percent = 5 (from sale condition column N_EXTRA_BILL_OF_EXCHANGE_PERCENT).
--
-- Code path (ExtraBillProformaIssueServiceImpl#calculateAndSetExtraAmount,
-- lines 325-334 -> #calculateExtraBillContext, lines 304-322):
--   extraPercentRatio = 5 / 100                               = 0.05
--   finalPrice        = 642170736000 * (1 + 0.05)  scale 2    = 674279272800.00
--   extraAmount       = 674279272800 - 642170736000           = 32108536800.00
--
-- N_TOTAL_AMOUNT and N_VAT_AMOUNT (VAT is always computed on totalAmount only)
-- and N_CREDIT_PART are NOT affected by the extra-bill percent, so they stay as is.
-- Detail 5284 (CANCELED, performa 140502514) must NOT be touched.
-- =====================================================================

UPDATE T_INS_PERFORMA_DETAIL
SET N_EXTRA_BILL_OF_PERCENT = 5,                 -- sale condition percent
    N_EXTRA_BILL_OF_AMOUNT  = 32108536800,       -- ROUND(642170736000 * 5 / 100, 2)
    N_FINAL_PRICE           = 674279272800,      -- 642170736000 + 32108536800
    C_PROFORMA_FILE_ID      = NULL               -- reset wrong proforma file
WHERE ID = 5285
  AND F_PERFORMA_MASTER_ID = 4393
  AND C_PERFORMA_NO = '140502590'
  AND C_PROFORMA_REVERSAL_STATUS = 'EDITED'      -- skip CANCELED details
  AND N_TOTAL_AMOUNT = 642170736000;             -- safety: expected base amount

COMMIT;