-- =====================================================================
-- Fix script 3/3 — T_INS_PERFORMA_MASTER
-- Master 4670 / contract 1405465322001
--
-- The affected non-canceled detail is 5572 (EDITED). Detail 5571 is
-- CANCELED and is excluded from the corrected master final amount.
-- Following the existing fix-script roll-up convention:
--   master total final amount = 1,247,868,984,000 * (1 + 5 / 100)
--                             = 1,310,262,433,200
-- Other master totals are unchanged because the extra-bill percentage only
-- changes the final price/amount calculated by ExtraBillProformaIssueServiceImpl.
-- =====================================================================

UPDATE T_INS_PERFORMA_MASTER
SET N_TOTAL_FINAL_AMOUNT = 1310262433200
WHERE ID = 4670
  AND N_CONTRACT_NO = 1405465322001;

COMMIT;
