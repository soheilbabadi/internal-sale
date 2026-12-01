-- =====================================================================
-- Fix script 3/3 — T_INS_PERFORMA_MASTER
-- Master 4349 / contract 1405423790001
--
-- Source JSON: masterDTO with id = 4349
--   totalFinalAmount (N_TOTAL_FINAL_AMOUNT) = 715249920000 (wrong)
--   totalCashAmount / totalCreditAmount / totalVatAmount / creditPart /
--   totalQuantity stay unchanged (not affected by the extra-bill percent).
--
-- Roll-up rule (ExtraBillProformaIssueServiceImpl#updateProformaExtraBillPercent
-- -> detail.getFinalPrice() accumulated into totalFinal):
--   master.totalFinalAmount = SUM(detail.N_FINAL_PRICE) of ACTIVE details only
--                           = detail 5238 (EDITED) + detail 5237 (CANCELED, excluded)
--                           = 682738560000
--
-- Arithmetic check:
--   650227200000  (detail 5238 N_TOTAL_AMOUNT)
-- + 32511360000   (5% extra bill amount)
-- = 682738560000
-- =====================================================================

UPDATE T_INS_PERFORMA_MASTER
SET N_TOTAL_FINAL_AMOUNT = 682738560000       -- SUM of finalPrice of non-CANCELED details
WHERE ID = 4349
  AND N_CONTRACT_NO = 1405423790001;

COMMIT;