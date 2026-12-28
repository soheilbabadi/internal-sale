-- =====================================================================
-- Fix script 2/3 — T_INS_PERFORMA_DETAIL
-- Master 4670 / contract 1405465322001 / detail 5572 (performa 140502828)
--
-- Source JSON: detailDtoList entry with id = 5572. Status is EDITED;
-- canceled detail 5571 is intentionally not changed.
--
-- ExtraBillProformaIssueServiceImpl#calculateAndSetExtraAmount applies 5%
-- to N_TOTAL_AMOUNT:
--   extraBillOfAmount = 1,247,868,984,000 * 5 / 100 = 62,393,449,200
--   finalPrice        = 1,247,868,984,000 + 62,393,449,200
--                     = 1,310,262,433,200
-- VAT and credit part are unchanged. Clear the old proforma file reference.
-- =====================================================================

UPDATE T_INS_PERFORMA_DETAIL
SET N_EXTRA_BILL_OF_PERCENT = 5,
    N_EXTRA_BILL_OF_AMOUNT  = 62393449200,
    N_FINAL_PRICE           = 1310262433200,
    C_PROFORMA_FILE_ID      = NULL
WHERE ID = 5572
  AND F_PERFORMA_MASTER_ID = 4670
  AND C_PERFORMA_NO = '140502828'
  AND C_PROFORMA_REVERSAL_STATUS = 'EDITED'
  AND N_TOTAL_AMOUNT = 1247868984000;

COMMIT;
