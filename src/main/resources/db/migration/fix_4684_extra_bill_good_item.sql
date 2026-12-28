-- =====================================================================
-- Fix script 1/3 — T_INS_PERFORMA_GOOD_ITEM
-- Master 4684 / contract 1405465677001 / detail 5587 (performa 140502840)
--
-- Source JSON: proformaGoodItemDtos entry with id = 4646,
-- proformaDetailId = 5587. Extra-bill percent for the EDITED detail is 5.
--
-- ExtraBillProformaIssueServiceImpl#updateProformaExtraBillPercent updates
-- N_FINAL_AMOUNT from N_TOTAL_AMOUNT using calculateExtraBillContext:
--   finalAmount = 1,247,868,984,000 * (1 + 5 / 100)
--               = 1,310,262,433,200
--
-- Cash/credit split, VAT, unit prices, and quantities are unchanged.
-- Detail 5586 is CANCELED and is not changed by this script.
-- =====================================================================

UPDATE T_INS_PERFORMA_GOOD_ITEM
SET N_FINAL_AMOUNT = 1310262433200
WHERE ID = 4646
  AND F_PERFORMA_DETAIL_ID = 5587
  AND N_TOTAL_AMOUNT = 1247868984000;

COMMIT;
