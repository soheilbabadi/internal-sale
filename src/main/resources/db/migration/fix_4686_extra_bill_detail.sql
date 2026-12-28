-- =====================================================================
-- Fix script 2/3 — T_INS_PERFORMA_DETAIL
-- Master 4686 / contract 1405461215001 / detail 5591 (performa 140502842)
--
-- Source JSON: detailDtoList entry with id = 5591. Status is EDITED;
-- canceled detail 5590 is intentionally not changed.
--
-- ExtraBillProformaIssueServiceImpl#calculateAndSetExtraAmount applies 5%
-- to N_TOTAL_AMOUNT:
--   extraBillOfAmount = 587,192,176,000 * 5 / 100 = 29,359,608,800
--   finalPrice        = 587,192,176,000 + 29,359,608,800
--                     = 616,551,784,800
-- VAT and credit part are unchanged. Clear the old proforma file reference.
-- =====================================================================

UPDATE T_INS_PERFORMA_DETAIL
SET N_EXTRA_BILL_OF_PERCENT = 5,
    N_EXTRA_BILL_OF_AMOUNT  = 29359608800,
    N_FINAL_PRICE           = 616551784800,
    C_PROFORMA_FILE_ID      = NULL
WHERE ID = 5591
  AND F_PERFORMA_MASTER_ID = 4686
  AND C_PERFORMA_NO = '140502842'
  AND C_PROFORMA_REVERSAL_STATUS = 'EDITED'
  AND N_TOTAL_AMOUNT = 587192176000;

COMMIT;
