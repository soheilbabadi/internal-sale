-- =====================================================================
-- Fix script 2/3 — T_INS_PERFORMA_DETAIL
-- Master 4396 / contract 1405423806001 / detail 5290 (performa 140502592)
--
-- Source JSON: detailDtoList entry with id = 5290
--   totalAmount        (N_TOTAL_AMOUNT)            = 648514416000 (unchanged)
--   finalPrice         (N_FINAL_PRICE)             = 713365857600 (wrong)
--   extraBillOfPercent (N_EXTRA_BILL_OF_PERCENT)   = 0            (wrong)
--   extraBillOfAmount  (N_EXTRA_BILL_OF_AMOUNT)    = 0            (wrong)
--   proformaFileId     (C_PROFORMA_FILE_ID)        = f6e802d4-1ba8-46aa-82a3-8e78d88e19da
--   proformaIssueType  (C_PROFORMA_ISSUE_TYPE)     = EXTRA_BILL_OF_EXCHANGE
--   reversalStatus     (C_PROFORMA_REVERSAL_STATUS)= EDITED
--
-- Correct percent = 5 (from sale condition column N_EXTRA_BILL_OF_EXCHANGE_PERCENT).
--
-- Code path (ExtraBillProformaIssueServiceImpl#calculateAndSetExtraAmount,
-- lines 325-334 -> #calculateExtraBillContext, lines 304-322):
--   extraPercentRatio = 5 / 100                               = 0.05
--   finalPrice        = 648514416000 * (1 + 0.05)  scale 2    = 680940136800.00
--   extraAmount       = 680940136800 - 648514416000           = 32425720800.00
--
-- N_TOTAL_AMOUNT and N_VAT_AMOUNT (VAT is always computed on totalAmount only)
-- and N_CREDIT_PART are NOT affected by the extra-bill percent, so they stay as is.
-- Detail 5289 (CANCELED, performa 140502517) must NOT be touched.
-- =====================================================================

UPDATE T_INS_PERFORMA_DETAIL
SET N_EXTRA_BILL_OF_PERCENT = 5,                 -- sale condition percent
    N_EXTRA_BILL_OF_AMOUNT  = 32425720800,       -- ROUND(648514416000 * 5 / 100, 2)
    N_FINAL_PRICE           = 680940136800,      -- 648514416000 + 32425720800
    C_PROFORMA_FILE_ID      = NULL               -- reset wrong proforma file
WHERE ID = 5290
  AND F_PERFORMA_MASTER_ID = 4396
  AND C_PERFORMA_NO = '140502592'
  AND C_PROFORMA_REVERSAL_STATUS = 'EDITED'      -- skip CANCELED details
  AND N_TOTAL_AMOUNT = 648514416000;             -- safety: expected base amount

COMMIT;
