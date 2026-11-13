-- BigBuckz Sprint 4 | non-mutating verification and accounting diagnostics
-- Run AFTER migration in Supabase SQL Editor. If any exception is raised,
-- stop release and investigate; the final SELECTs may reveal known opening imbalance.
BEGIN READ ONLY;
SELECT 's4 schema' AS check_name,
       EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema='public'
        AND table_name='journal_entries' AND column_name='entry_kind') AS passed;
SELECT entry_kind,status,COUNT(*) AS journal_count
  FROM public.journal_entries GROUP BY entry_kind,status ORDER BY entry_kind,status;
SELECT COUNT(*) AS s4_adjustment_count FROM public.v_bb_s4_adjusting_journals;
SELECT COUNT(*) AS unapproved_ledger_rows
FROM public.ledger_entries l JOIN public.journal_entries j ON j.id=l.journal_entry_id
WHERE j.status<>'APPROVED';
SELECT journal_id,entry_kind,status,journal_line_count,posted_line_count,ledger_row_count
FROM public.v_bb_s4_posting_audit
WHERE (status='APPROVED' AND (journal_line_count<>posted_line_count OR journal_line_count<>ledger_row_count))
   OR (status<>'APPROVED' AND ledger_row_count<>0)
ORDER BY journal_id;
SELECT journal_id,entry_kind,status,journal_debits,journal_credits
FROM public.v_bb_s4_posting_audit
WHERE status='APPROVED' AND journal_debits<>journal_credits;
-- The backup has a $100 one-sided initial balance on TestAccount.
-- An unbalanced trial balance is correctly REPORTED, not silently balanced.
SELECT * FROM public.bb_s4_financial_summary(DATE '2010-04-01',DATE '2010-04-30');
SELECT * FROM public.bb_s4_trial_balance(DATE '2010-04-30') ORDER BY account_number;
SELECT * FROM public.bb_s4_income_statement(DATE '2010-04-01',DATE '2010-04-30');
SELECT * FROM public.bb_s4_retained_earnings(DATE '2010-04-01',DATE '2010-04-30');
SELECT * FROM public.bb_s4_balance_sheet(DATE '2010-04-30') ORDER BY section,account_number NULLS LAST;
-- Current-year/whole-history examples: use your actual required accounting period.
SELECT * FROM public.bb_s4_financial_summary(DATE '2026-01-01',CURRENT_DATE);
ROLLBACK;
