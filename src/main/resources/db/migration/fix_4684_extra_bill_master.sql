-- =====================================================================
-- Fix script 3/3 — T_INS_PERFORMA_MASTER
-- Master 4684 / contract 1405465677001
--
-- The affected non-canceled detail is 5587 (EDITED). Detail 5586 is
-- CANCELED and is excluded from the corrected master final amount.
-- Following the existing fix-script roll-up convention:
--   master total final amount = 1,247,868,984,000 * (1 + 5 / 100)
--                             = 1,310,262,433,200
-- Other master totals are unchanged because the extra-bill percentage only
-- changes the final price/amount calculated by ExtraBillProformaIssueServiceImpl.
-- =====================================================================

UPDATE T_INS_PERFORMA_MASTER
SET N_TOTAL_FINAL_AMOUNT = 1310262433200
WHERE ID = 4684
  AND N_CONTRACT_NO = 1405465677001;

COMMIT;
