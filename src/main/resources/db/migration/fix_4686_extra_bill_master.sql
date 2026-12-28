-- =====================================================================
-- Fix script 3/3 — T_INS_PERFORMA_MASTER
-- Master 4686 / contract 1405461215001
--
-- The affected non-canceled detail is 5591 (EDITED). Detail 5590 is
-- CANCELED and is excluded from the corrected master final amount.
-- Following the existing fix-script roll-up convention:
--   master total final amount = 587,192,176,000 * (1 + 5 / 100)
--                             = 616,551,784,800
-- Other master totals are unchanged because the extra-bill percentage only
-- changes the final price/amount calculated by ExtraBillProformaIssueServiceImpl.
-- =====================================================================

UPDATE T_INS_PERFORMA_MASTER
SET N_TOTAL_FINAL_AMOUNT = 616551784800
WHERE ID = 4686
  AND N_CONTRACT_NO = 1405461215001;

COMMIT;
