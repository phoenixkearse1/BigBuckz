-- BigBuckz Sprint 4 independent read-only production checks.
-- No INSERT, UPDATE, DELETE, role changes or financial postings.
-- Change date bounds to the SAME dates selected in the browser report.
-- Save query-result screenshots and JSON alongside the Playwright evidence.
BEGIN READ ONLY;

-- ACCT-001: every approved journal has complete one-to-one postings;
-- ACCT-002: no unapproved journal has posted ledger rows.
SELECT journal_id,entry_kind,status,journal_line_count,posted_line_count,
       ledger_row_count,journal_debits,journal_credits
FROM public.v_bb_s4_posting_audit
WHERE (status='APPROVED'
      AND (journal_line_count<>posted_line_count OR journal_line_count<>ledger_row_count
           OR journal_debits<>journal_credits))
   OR (status<>'APPROVED' AND ledger_row_count<>0)
ORDER BY journal_id;

-- ACCT-003: direct duplicate ledger mapping to the same journal line.
SELECT journal_entry_line_id,COUNT(*) AS duplicate_count
FROM public.ledger_entries
GROUP BY journal_entry_line_id
HAVING COUNT(*)>1;

-- ACCT-004: summary and financial equation checks, as-of current date.
WITH s AS (
  SELECT * FROM public.bb_s4_financial_summary(DATE '2026-01-01',CURRENT_DATE)
)
SELECT report_from,report_to,trial_debits,trial_credits,trial_difference,
       revenue,expenses,net_income,
       beginning_retained_earnings,dividends,ending_retained_earnings,
       assets,liabilities,equity,balance_sheet_difference,
       ABS(trial_debits-trial_credits)<0.005 AS tb_eq,
       ABS(revenue-expenses-net_income)<0.005 AS is_eq,
       ABS(assets-liabilities-equity)<0.005 AS bs_eq,
       is_trial_balanced,is_balance_sheet_balanced
FROM s;

-- ACCT-005: trial-balance independently aggregated from all account output rows.
WITH individual AS (
 SELECT COALESCE(SUM(debit_balance),0) AS debits,
        COALESCE(SUM(credit_balance),0) AS credits
 FROM public.bb_s4_trial_balance(CURRENT_DATE)
),
summary AS (
 SELECT trial_debits,trial_credits FROM public.bb_s4_financial_summary(DATE '2026-01-01',CURRENT_DATE)
)
SELECT individual.*,summary.trial_debits,summary.trial_credits,
       ABS(individual.debits-summary.trial_debits)<0.005 AS debits_match,
       ABS(individual.credits-summary.trial_credits)<0.005 AS credits_match
FROM individual CROSS JOIN summary;

-- ACCT-006: revenue + expenses by account reconcile to period totals.
WITH lines AS (
 SELECT category,COALESCE(SUM(period_amount),0) AS amount
 FROM public.bb_s4_income_statement(DATE '2026-01-01',CURRENT_DATE)
 GROUP BY category
),
summary AS (
 SELECT revenue, expenses FROM public.bb_s4_financial_summary(DATE '2026-01-01',CURRENT_DATE)
)
SELECT summary.revenue,summary.expenses,
       COALESCE((SELECT amount FROM lines WHERE lower(category)='revenue'),0) AS revenue_by_account,
       COALESCE((SELECT amount FROM lines WHERE lower(category)='expense'),0) AS expense_by_account
FROM summary;

-- ACCT-007: Retained Earnings arithmetic includes any direct retained-earnings change.
SELECT beginning_retained_earnings, net_income,period_dividends,direct_re_change,
       ending_retained_earnings,
       ABS(beginning_retained_earnings+net_income-period_dividends
           +direct_re_change-ending_retained_earnings)<0.005 AS bridge_balanced
FROM public.bb_s4_retained_earnings(DATE '2026-01-01',CURRENT_DATE);

-- ACCT-008: synthetic/unclosed current-period gain/loss appears once in Balance Sheet.
SELECT section,account_id,account_number,account_name,amount
FROM public.bb_s4_balance_sheet(CURRENT_DATE)
WHERE account_id IS NULL OR lower(account_name) LIKE '%income%';

-- ACCT-009: protected error-message codes are populated.
SELECT error_code,COUNT(*) AS catalog_rows
FROM public.journal_error_messages
WHERE error_code LIKE 'S4%'
GROUP BY error_code ORDER BY error_code;

-- ACCT-010: all approved ADJUSTING entries in register, for traceability.
SELECT j.id AS journal_id,j.entry_kind,j.status,j.entry_date,
       j.created_by_user_id,j.reviewed_by_user_id
FROM public.journal_entries j
WHERE j.entry_kind='ADJUSTING' AND j.status='APPROVED'
ORDER BY j.id DESC LIMIT 30;

ROLLBACK;
