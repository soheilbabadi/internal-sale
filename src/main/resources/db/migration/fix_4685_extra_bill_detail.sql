-- =====================================================================
-- Fix script 2/3 — T_INS_PERFORMA_DETAIL
-- Master 4685 / contract 1405461216001 / detail 5589 (performa 140502841)
--
-- Source JSON: detailDtoList entry with id = 5589. Status is EDITED;
-- canceled detail 5588 is intentionally not changed.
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
WHERE ID = 5589;


COMMIT;
