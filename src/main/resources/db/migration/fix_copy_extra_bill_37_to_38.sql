-- =====================================================================
-- Data fix: T_INS_EXTRA_BANK_BILL (extra bill / برات الکترونیک)
-- Master 3742, detail 4620, trade 51819, contract 1405347591001
--
-- Bill id=37 (source, workflowApproveStatus=CANCELED) has all bank/bill
-- fields populated. Bill id=38 (target, workflowApproveStatus=ACCEPTED)
-- was created empty (only ids/process).
--
-- Action: copy all business fields from id=37 to id=38, EXCEPT
--   - workflowApproveStatus: 38 stays ACCEPTED, 37 set to CANCELED
--   - acknowledgment: 38 -> FINISHED, 37 -> CANCELED
--     (matches ExtraBillStepDetectorImpl.detectStep:
--      ACCEPTED => FINISHED, CANCELED => CANCELED)
--   - id / processId / reversalProcessId / audit columns are NOT copied
--
-- Source values taken from GET /api/v1/ins/extra-bill/get-by-master/3742:
--   issuerBankId=40606, issuerBankName='بانک رفاه کارگران',
--   branchCode='1097', branchName='عبدالرزاق اصفهان',
--   paymentCity='اصفهان', agentBankId=8, agentBankName='بانک رفاه کارگران',
--   nosaCode='109/180508003', sepamCode='0030005106684804',
--   treasuryId='9421885036116646',
--   issueDate=1792803600000 (epoch ms), dueDate=1797987600000,
--   extraBillFileId='d01c96d7-2406-4b39-95c1-3c9484b98161',
--   dispatchAttachmentId='97f817ce-980a-4f97-8071-0c7fee5c087c'
-- =====================================================================

-- 1) Target bill id=38: copy business fields from id=37
UPDATE T_INS_EXTRA_BANK_BILL t
SET t.N_ISSUER_BANK_ID        = (SELECT s.N_ISSUER_BANK_ID    FROM T_INS_EXTRA_BANK_BILL s WHERE s.ID = 37),
    t.C_ISSUER_BANK_NAME      = (SELECT s.C_ISSUER_BANK_NAME  FROM T_INS_EXTRA_BANK_BILL s WHERE s.ID = 37),
    t.C_BRANCH_CODE           = (SELECT s.C_BRANCH_CODE       FROM T_INS_EXTRA_BANK_BILL s WHERE s.ID = 37),
    t.C_BRANCH_NAME           = (SELECT s.C_BRANCH_NAME       FROM T_INS_EXTRA_BANK_BILL s WHERE s.ID = 37),
    t.C_PAYMENT_CITY          = (SELECT s.C_PAYMENT_CITY      FROM T_INS_EXTRA_BANK_BILL s WHERE s.ID = 37),
    t.N_AGENT_BANK_ID         = (SELECT s.N_AGENT_BANK_ID     FROM T_INS_EXTRA_BANK_BILL s WHERE s.ID = 37),
    t.C_AGENT_BANK_NAME       = (SELECT s.C_AGENT_BANK_NAME   FROM T_INS_EXTRA_BANK_BILL s WHERE s.ID = 37),
    t.C_NOSA_CODE             = (SELECT s.C_NOSA_CODE         FROM T_INS_EXTRA_BANK_BILL s WHERE s.ID = 37),
    t.C_SEPAM_CODE            = (SELECT s.C_SEPAM_CODE        FROM T_INS_EXTRA_BANK_BILL s WHERE s.ID = 37),
    t.C_TREASURY_ID           = (SELECT s.C_TREASURY_ID       FROM T_INS_EXTRA_BANK_BILL s WHERE s.ID = 37),
    t.D_ISSUE_DATE            = (SELECT s.D_ISSUE_DATE        FROM T_INS_EXTRA_BANK_BILL s WHERE s.ID = 37),
    t.D_DUE_DATE              = (SELECT s.D_DUE_DATE          FROM T_INS_EXTRA_BANK_BILL s WHERE s.ID = 37),
    t.C_EXTRA_BILL_FILE_ID    = (SELECT s.C_EXTRA_BILL_FILE_ID FROM T_INS_EXTRA_BANK_BILL s WHERE s.ID = 37),
    t.C_DISPATCH_FILE_ID      = (SELECT s.C_DISPATCH_FILE_ID  FROM T_INS_EXTRA_BANK_BILL s WHERE s.ID = 37),
    t.C_ACKNOWLEDGMENT        = 'FINISHED',
    t.D_LAST_MODIFIED_DATE    = SYSDATE
WHERE t.ID = 38;

-- 2) Source bill id=37: ensure terminal statuses
--    (workflowApproveStatus already CANCELED in DB; enforced defensively)
UPDATE T_INS_EXTRA_BANK_BILL s
SET s.C_WORKFLOW_APPROVE_STATUS = 'CANCELED',
    s.C_ACKNOWLEDGMENT          = 'CANCELED',
    s.D_LAST_MODIFIED_DATE      = SYSDATE
WHERE s.ID = 37
  AND (NVL(s.C_WORKFLOW_APPROVE_STATUS, 'X') <> 'CANCELED'
       OR NVL(s.C_ACKNOWLEDGMENT, 'X') <> 'CANCELED');

-- 3) Verification (run before COMMIT)
SELECT ID,
       C_WORKFLOW_APPROVE_STATUS,
       C_ACKNOWLEDGMENT,
       N_ISSUER_BANK_ID,
       C_ISSUER_BANK_NAME,
       C_BRANCH_CODE,
       C_BRANCH_NAME,
       C_PAYMENT_CITY,
       N_AGENT_BANK_ID,
       C_AGENT_BANK_NAME,
       C_NOSA_CODE,
       C_SEPAM_CODE,
       C_TREASURY_ID,
       TO_CHAR(D_ISSUE_DATE, 'YYYY-MM-DD') AS ISSUE_DATE,
       TO_CHAR(D_DUE_DATE, 'YYYY-MM-DD')   AS DUE_DATE,
       C_EXTRA_BILL_FILE_ID,
       C_DISPATCH_FILE_ID
FROM T_INS_EXTRA_BANK_BILL
WHERE ID IN (37, 38)
ORDER BY ID;

COMMIT;
