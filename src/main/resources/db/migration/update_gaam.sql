-- 1) GOOD_ITEM: apply +5% to item monetary fields (for master 3932)
UPDATE T_INS_PERFORMA_GOOD_ITEM g
SET
    g.N_CASH_AMOUNT       = ROUND(NVL(g.N_CASH_AMOUNT, 0) * 1.05, 2),
    g.N_CREDIT_AMOUNT     = ROUND(NVL(g.N_CREDIT_AMOUNT, 0) * 1.05, 2),
    g.N_TOTAL_AMOUNT      = ROUND(NVL(g.N_TOTAL_AMOUNT, 0) * 1.05, 2),
    g.N_VAT_CASH_AMOUNT   = ROUND(NVL(g.N_VAT_CASH_AMOUNT, 0) * 1.05, 2),
    g.N_VAT_CREDIT_AMOUNT = ROUND(NVL(g.N_VAT_CREDIT_AMOUNT, 0) * 1.05, 2),
    g.N_VAT_AMOUNT        = ROUND(NVL(g.N_VAT_AMOUNT, 0) * 1.05, 2),
    g.N_FINAL_AMOUNT      = ROUND(NVL(g.N_FINAL_AMOUNT, 0) * 1.05, 2)
WHERE g.F_PERFORMA_DETAIL_ID IN (
    SELECT d.ID
    FROM T_INS_PERFORMA_DETAIL d
    WHERE d.F_PERFORMA_MASTER_ID = 3932 AND g.id=3818
);


-- 2) DETAIL: recalc from GOOD_ITEM + set extra percent and GAM values (master 3932, percent=5)
UPDATE T_INS_PERFORMA_DETAIL d
SET
    d.N_TOTAL_AMOUNT = (
        SELECT NVL(SUM(g.N_TOTAL_AMOUNT), 0)
        FROM T_INS_PERFORMA_GOOD_ITEM g
        WHERE g.F_PERFORMA_DETAIL_ID = d.ID
    ),
    d.N_VAT_AMOUNT = (
        SELECT NVL(SUM(g.N_VAT_AMOUNT), 0)
        FROM T_INS_PERFORMA_GOOD_ITEM g
        WHERE g.F_PERFORMA_DETAIL_ID = d.ID
    ),
    d.N_EXTRA_BILL_OF_PERCENT = 5,
    d.N_FINAL_PRICE = ROUND((
                                SELECT NVL(SUM(g.N_TOTAL_AMOUNT), 0)
                                FROM T_INS_PERFORMA_GOOD_ITEM g
                                WHERE g.F_PERFORMA_DETAIL_ID = d.ID
                            ) * 1.05, 2),
    d.N_EXTRA_BILL_OF_AMOUNT = ROUND(ROUND((
                                                        SELECT NVL(SUM(g.N_TOTAL_AMOUNT), 0)
                                                        FROM T_INS_PERFORMA_GOOD_ITEM g
                                                        WHERE g.F_PERFORMA_DETAIL_ID = d.ID
                                                    ) * 1.05, 2) * 0.05, 2),
    d.N_GAM_CERTIFICATE_COUNT = CEIL(ROUND((
                                               SELECT NVL(SUM(g.N_TOTAL_AMOUNT), 0)
                                               FROM T_INS_PERFORMA_GOOD_ITEM g
                                               WHERE g.F_PERFORMA_DETAIL_ID = d.ID
                                           ) * 1.05, 2) / 1000000)
WHERE d.F_PERFORMA_MASTER_ID = 3932 AND d.ID=4794;

-- 3) MASTER: refresh aggregate totals for master 3932
UPDATE T_INS_PERFORMA_MASTER m
SET
    m.N_TOTAL_CASH_AMOUNT = (
        SELECT NVL(SUM(g.N_CASH_AMOUNT), 0)
        FROM T_INS_PERFORMA_GOOD_ITEM g
                 JOIN T_INS_PERFORMA_DETAIL d ON d.ID = g.F_PERFORMA_DETAIL_ID
        WHERE d.F_PERFORMA_MASTER_ID = m.ID
    ),
    m.N_TOTAL_CREDIT_AMOUNT = (
        SELECT NVL(SUM(g.N_CREDIT_AMOUNT), 0)
        FROM T_INS_PERFORMA_GOOD_ITEM g
                 JOIN T_INS_PERFORMA_DETAIL d ON d.ID = g.F_PERFORMA_DETAIL_ID
        WHERE d.F_PERFORMA_MASTER_ID = m.ID
    ),
    m.N_TOTAL_VAT_AMOUNT = (
        SELECT NVL(SUM(g.N_VAT_AMOUNT), 0)
        FROM T_INS_PERFORMA_GOOD_ITEM g
                 JOIN T_INS_PERFORMA_DETAIL d ON d.ID = g.F_PERFORMA_DETAIL_ID
        WHERE d.F_PERFORMA_MASTER_ID = m.ID
    ),
    m.N_TOTAL_QUANTITY = (
        SELECT NVL(SUM(g.N_QUANTITY), 0)
        FROM T_INS_PERFORMA_GOOD_ITEM g
                 JOIN T_INS_PERFORMA_DETAIL d ON d.ID = g.F_PERFORMA_DETAIL_ID
        WHERE d.F_PERFORMA_MASTER_ID = m.ID
    ),
    m.N_TOTAL_FINAL_AMOUNT = (
        SELECT NVL(SUM(d.N_FINAL_PRICE), 0)
        FROM T_INS_PERFORMA_DETAIL d
        WHERE d.F_PERFORMA_MASTER_ID = m.ID
    )
WHERE m.ID = 3932;