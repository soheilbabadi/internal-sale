-- =====================================================================
-- Fix script 3/3 — T_INS_PERFORMA_MASTER
-- Master 4396 / contract 1405423806001
--
-- Source JSON: masterDTO with id = 4396
--   totalFinalAmount (N_TOTAL_FINAL_AMOUNT) = 713365857600 (wrong)
--   totalCashAmount / totalCreditAmount / totalVatAmount / creditPart /
--   totalQuantity stay unchanged (not affected by the extra-bill percent).
--
-- Roll-up rule (ExtraBillProformaIssueServiceImpl#updateProformaExtraBillPercent,
-- lines 366-405 -> detail.getFinalPrice() accumulated into totalFinal):
--   master.totalFinalAmount = SUM(finalPrice) of ACTIVE details only
--                           = detail 5289 (CANCELED, excluded)
--                           + detail 5290 (EDITED, included)
--                           = 680940136800
--
-- Arithmetic check:
--   648514416000  (detail 5290 N_TOTAL_AMOUNT)
-- + 32425720800   (5% extra bill amount = ROUND(648514416000 * 5 / 100, 2))
-- = 680940136800  (= updated N_FINAL_PRICE of detail 5290 and
--                  N_FINAL_AMOUNT of good item 4363)
--
-- Note: same roll-up convention as the read path
-- (ProformaContractServiceImpl#calculateTotalsWithFilter with
--  proformaReversalStatus != CANCELED) and the same convention used by
-- fix_4349_extra_bill_master.sql.
-- =====================================================================

UPDATE T_INS_PERFORMA_MASTER
SET N_TOTAL_FINAL_AMOUNT = 680940136800       -- SUM of finalPrice of non-CANCELED details
WHERE ID = 4396
  AND N_CONTRACT_NO = 1405423806001;

COMMIT;
