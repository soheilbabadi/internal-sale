-- =====================================================================
-- Fix script 1/3 — T_INS_PERFORMA_GOOD_ITEM
-- Master 4393 / contract 1405423825001 / detail 5285 (performa 140502590)
--
-- Source JSON: proformaGoodItemDtos entry with id = 4358, proformaDetailId = 5285
--   totalAmount (N_TOTAL_AMOUNT) = 642170736000   (unchanged)
--   finalAmount (N_FINAL_AMOUNT) = 706387809600   (stored with extraBillOfPercent = 0)
--   (other fields of the item: quantity 20000, unitPrice 30369000, vatPercent 10,
--    vatAmount 64217073600, cashAmount 121476000000, creditAmount 520694736000,
--    vatCashAmount 12147600000, vatCreditAmount 52069473600,
--    unitPriceCash 30369000, unitPriceCredit 32543421, creditQuantity 16000)
--
-- Correct extraBillOfPercent for this detail (proformaIssueType =
-- EXTRA_BILL_OF_EXCHANGE, proformaReversalStatus = EDITED) is 5.
--
-- Code path (ExtraBillProformaIssueServiceImpl#updateProformaExtraBillPercent
-- -> #calculateExtraBillContext, lines 304-322):
--   extraPercentRatio = 5 / 100                                  = 0.05
--   finalPrice        = 642170736000 * (1 + 0.05)  scale 2       = 674279272800.00
--   extraAmount       = 674279272800 - 642170736000              = 32108536800.00
--
-- Only N_FINAL_AMOUNT is updated. VAT (N_VAT_AMOUNT), the cash/credit split
-- (N_CASH_AMOUNT / N_CREDIT_AMOUNT / N_VAT_CASH_AMOUNT / N_VAT_CREDIT_AMOUNT),
-- unit prices and quantities are NOT recalculated by the code when only the
-- extra-bill percent changes, so they are intentionally left untouched.
-- Item 4357 / detail 5284 (CANCELED) must NOT be touched.
-- =====================================================================

UPDATE T_INS_PERFORMA_GOOD_ITEM
SET N_FINAL_AMOUNT = 741690852480          -- 642170736000 + ROUND(642170736000 * 5 / 100, 2)
WHERE ID = 4358
  AND F_PERFORMA_DETAIL_ID = 5285
  AND N_TOTAL_AMOUNT = 642170736000;       -- safety: expected base amount

COMMIT;