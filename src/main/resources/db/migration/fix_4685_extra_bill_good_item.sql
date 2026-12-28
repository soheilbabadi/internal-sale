-- =====================================================================
-- Fix script 1/3 — T_INS_PERFORMA_GOOD_ITEM
-- Master 4685 / contract 1405461216001 / detail 5589 (performa 140502841)
--
-- Source JSON: proformaGoodItemDtos entry with id = 4648,
-- proformaDetailId = 5589. Extra-bill percent for the EDITED detail is 5.
--
-- ExtraBillProformaIssueServiceImpl#updateProformaExtraBillPercent updates
-- N_FINAL_AMOUNT from N_TOTAL_AMOUNT using calculateExtraBillContext:
--   finalAmount = 587,192,176,000 * (1 + 5 / 100)
--               = 616,551,784,800
--
-- Cash/credit split, VAT, unit prices, and quantities are unchanged.
-- Detail 5588 is CANCELED and is not changed by this script.
-- =====================================================================

UPDATE T_INS_PERFORMA_GOOD_ITEM
SET N_FINAL_AMOUNT = 616551784800
WHERE ID = 4648
  AND F_PERFORMA_DETAIL_ID = 5589
  AND N_TOTAL_AMOUNT = 587192176000;

COMMIT;
