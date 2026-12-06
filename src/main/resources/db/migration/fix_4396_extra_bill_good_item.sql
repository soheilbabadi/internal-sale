-- =====================================================================
-- Fix script 1/3 — T_INS_PERFORMA_GOOD_ITEM
-- Master 4396 / contract 1405423806001 / detail 5290 (performa 140502592)
--
-- Source JSON: proformaGoodItemDtos entry with id = 4363, proformaDetailId = 5290
--   totalAmount (N_TOTAL_AMOUNT) = 648514416000   (unchanged)
--   finalAmount (N_FINAL_AMOUNT) = 713365857600   (stored with extraBillOfPercent = 0)
--   (other fields of the item: quantity 20000, unitPrice 30669000, vatPercent 10,
--    vatAmount 64851441600, cashAmount 122676000000, creditAmount 525838416000,
--    vatCashAmount 12267600000, vatCreditAmount 52583841600,
--    unitPriceCash 30669000, unitPriceCredit 32864901, creditQuantity 16000)
--
-- Correct extraBillOfPercent for this detail (proformaIssueType =
-- EXTRA_BILL_OF_EXCHANGE, proformaReversalStatus = EDITED) is 5.
--
-- Code path (ExtraBillProformaIssueServiceImpl#updateProformaExtraBillPercent
-- -> #calculateExtraBillContext, lines 304-322):
--   extraPercentRatio = 5 / 100                                  = 0.05
--   finalPrice        = 648514416000 * (1 + 0.05)  scale 2       = 680940136800.00
--   extraAmount       = 680940136800 - 648514416000              = 32425720800.00
--
-- Only N_FINAL_AMOUNT is updated. VAT (N_VAT_AMOUNT), the cash/credit split
-- (N_CASH_AMOUNT / N_CREDIT_AMOUNT / N_VAT_CASH_AMOUNT / N_VAT_CREDIT_AMOUNT),
-- unit prices and quantities are NOT recalculated by the code when only the
-- extra-bill percent changes, so they are intentionally left untouched.
-- Item 4362 / detail 5289 (CANCELED) must NOT be touched.
-- =====================================================================

UPDATE T_INS_PERFORMA_GOOD_ITEM
SET N_FINAL_AMOUNT = 680940136800          -- 648514416000 + ROUND(648514416000 * 5 / 100, 2)
WHERE ID = 4363
  AND F_PERFORMA_DETAIL_ID = 5290
  AND N_TOTAL_AMOUNT = 648514416000;       -- safety: expected base amount

COMMIT;
