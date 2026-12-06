-- =====================================================================
-- Fix script 3/3 — T_INS_PERFORMA_MASTER
-- Master 4393 / contract 1405423825001
--
-- Source JSON: masterDTO with id = 4393
--   totalFinalAmount (N_TOTAL_FINAL_AMOUNT) = 706387809600 (wrong)
--   totalCashAmount / totalCreditAmount / totalVatAmount / creditPart /
--   totalQuantity stay unchanged (not affected by the extra-bill percent).
--
-- Roll-up rule (ExtraBillProformaIssueServiceImpl#updateProformaExtraBillPercent,
-- lines 366-405 -> detail.getFinalPrice() accumulated into totalFinal):
--   master.totalFinalAmount = SUM(finalPrice) of ACTIVE details only
--                           = detail 5284 (CANCELED, excluded)
--                           + detail 5285 (EDITED, included)
--                           = 741690852480
--
-- Arithmetic check:
--   642170736000  (detail 5285 N_TOTAL_AMOUNT)
-- + 64217073600   (VAT, unchanged - always on totalAmount)
-- + 32108536800   (5% extra bill amount = ROUND(642170736000 * 5 / 100, 2))
-- = 741690852480  (= updated N_FINAL_AMOUNT of good item 4358)
--
-- Note: same roll-up convention as the read path
-- (ProformaContractServiceImpl#calculateTotalsWithFilter with
--  proformaReversalStatus != CANCELED).
-- =====================================================================

UPDATE T_INS_PERFORMA_MASTER
SET N_TOTAL_FINAL_AMOUNT = 741690852480       -- SUM of finalPrice of non-CANCELED details
WHERE ID = 4393
  AND N_CONTRACT_NO = 1405423825001;

COMMIT;