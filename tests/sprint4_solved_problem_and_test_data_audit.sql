-- BigBuckz professor feedback — READ-ONLY, no data is deleted or modified.
-- Reference: tests/e2e/sprint3/solved-problem.json
-- Addams & Family Inc. solved April 2010 exercise. Financials must be generated
-- with the correct period and complete solved-problem transactions. A separate
-- 2026 demo dataset must NOT be passed off as those expected 2010 statements.
BEGIN READ ONLY;

-- 1. Compare the April 2010 selected reporting period to the solved exercise.
-- Expected AFTER posting all six adjusting entries, BEFORE closing journals.
-- The current live dataset may include extraneous activity, so FAIL indicates
-- investigation, not permission to overwrite the database.
WITH actual AS (
 SELECT * FROM public.bb_s4_financial_summary(DATE '2010-04-01',DATE '2010-04-30')
)
SELECT report_from,report_to,
 trial_debits,trial_credits,
 (trial_debits=36195.00 AND trial_credits=36195.00) AS expected_adjusted_trial_balance,
 revenue, expenses,net_income,
 (revenue=13425.00 AND expenses=8900.00 AND net_income=4525.00) AS expected_solved_income,
 assets,liabilities,equity,
 (assets=26795.00 AND liabilities=2020.00 AND equity=24775.00) AS expected_solved_balance_sheet,
 trial_difference,balance_sheet_difference
FROM actual;

-- 2. Identify records whose descriptions suggest demo/test activity.
-- NEVER delete them automatically: a label alone does not establish test origin.
SELECT id,entry_kind,status,entry_date,description,created_by_user_id
FROM public.journal_entries
WHERE COALESCE(description,'') ILIKE ANY (
 ARRAY['%test%','%demo%','%dummy%','%sample%','%trial run%'])
ORDER BY id DESC LIMIT 200;

-- 3. List journals in the same April 2010 reporting period for manual
-- source-by-source comparison against the fixture before any corrections.
SELECT id,entry_kind,status,entry_date,description,created_by_user_id
FROM public.journal_entries
WHERE entry_date >= DATE '2010-04-01' AND entry_date <= DATE '2010-04-30'
ORDER BY entry_date,id;

-- 4. Flag opening balances that must not silently bypass double-entry postings.
SELECT id,account_number,account_name,normal_side,initial_balance
FROM public.accounts WHERE COALESCE(initial_balance,0) <> 0
ORDER BY account_number;

-- 5. Verify posting integrity and avoid apparent balance by adding arbitrary
-- opening balances. Zero rows expected when the audit view is consistent.
SELECT journal_id,entry_kind,status,journal_line_count,posted_line_count,
 ledger_row_count,journal_debits,journal_credits
FROM public.v_bb_s4_posting_audit
WHERE (status='APPROVED' AND
       (journal_line_count<>posted_line_count
        OR journal_line_count<>ledger_row_count
        OR journal_debits<>journal_credits))
   OR (status<>'APPROVED' AND ledger_row_count<>0)
ORDER BY journal_id;

ROLLBACK;
