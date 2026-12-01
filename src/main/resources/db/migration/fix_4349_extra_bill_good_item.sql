-- =====================================================================
-- Fix script 1/3 — T_INS_PERFORMA_GOOD_ITEM
-- Master 4349 / contract 1405423790001 / detail 5238 (performa 140502550)
--
-- Source JSON: proformaGoodItemDtos entry with id = 4309, proformaDetailId = 5238
--   totalAmount (N_TOTAL_AMOUNT) = 650227200000   (unchanged)
--   finalAmount (N_FINAL_AMOUNT) = 715249920000   (stored with extraBillOfPercent = 0)
--   (other fields of the item: quantity 20000, unitPrice 30750000, vatPercent 10,
--    vatAmount 65022720000, cashAmount 123000000000, creditAmount 527227200000)
--
-- Correct extraBillOfPercent for this detail (proformaIssueType =
-- EXTRA_BILL_OF_EXCHANGE, proformaReversalStatus = EDITED) is 5.
--
-- Code path (ExtraBillProformaIssueServiceImpl#updateProformaExtraBillPercent
-- -> #calculateExtraBillContext):
--   extraPercentRatio = 5 / 100                                  = 0.05
--   finalPrice        = 650227200000 * (1 + 0.05)  scale 2       = 682738560000.00
--   extraAmount       = 682738560000 - 650227200000              = 32511360000.00
--
-- Only N_FINAL_AMOUNT is updated. VAT (N_VAT_AMOUNT), the cash/credit split
-- (N_CASH_AMOUNT / N_CREDIT_AMOUNT / N_VAT_CASH_AMOUNT / N_VAT_CREDIT_AMOUNT),
-- unit prices and quantities are NOT recalculated by the code when only the
-- extra-bill percent changes, so they are intentionally left untouched.
-- =====================================================================

UPDATE T_INS_PERFORMA_GOOD_ITEM
SET N_FINAL_AMOUNT = 682738560000          -- 650227200000 + ROUND(650227200000 * 5 / 100, 2)
WHERE ID = 4309
  AND F_PERFORMA_DETAIL_ID = 5238
