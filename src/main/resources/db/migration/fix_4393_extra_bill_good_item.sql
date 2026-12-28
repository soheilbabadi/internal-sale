-- =====================================================================
-- Fix script 1/3 — T_INS_PERFORMA_GOOD_ITEM
-- Master 4670 / contract 1405465322001 / detail 5572 (performa 140502828)
--
-- Source JSON: proformaGoodItemDtos entry with id = 4631,
-- proformaDetailId = 5572. Extra-bill percent for the EDITED detail is 5.
--
-- ExtraBillProformaIssueServiceImpl#updateProformaExtraBillPercent updates
-- N_FINAL_AMOUNT from N_TOTAL_AMOUNT using calculateExtraBillContext:
--   finalAmount = 1,247,868,984,000 * (1 + 5 / 100)
--              = 1,310,262,433,200
--
-- Cash/credit split, VAT, unit prices, and quantities are unchanged.
-- Detail 5571 is CANCELED and is not changed by this script.
-- =====================================================================

UPDATE T_INS_PERFORMA_GOOD_ITEM
SET N_FINAL_AMOUNT = 1310262433200
WHERE ID = 4631
  AND F_PERFORMA_DETAIL_ID = 5572
  AND N_TOTAL_AMOUNT = 1247868984000;

COMMIT;
