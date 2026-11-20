-- Run after database/sprint4_year_end_adjusted_trial_balance.sql (read-only).
-- The original April 2010 solved-problem fixture expects:
-- adjusted TB 36,195; post-closing TB 27,295; net income 4,525;
-- balance sheet A=26,795, L=2,020, E=24,775.
BEGIN READ ONLY;

SELECT 'closing_entry_metadata' AS check_name, journal_id, classification_reason
FROM public.bb_s4_closing_journals WHERE journal_id=35;

SELECT 'adjusted_tb' AS check_name,
       SUM(debit_balance) AS debits,SUM(credit_balance) AS credits,
       SUM(debit_balance)=36195.00 AND SUM(credit_balance)=36195.00 AS expected
FROM public.bb_s4_trial_balance(DATE '2010-04-30');

SELECT 'year_end_adjusted_tb' AS check_name,
       SUM(debit_balance) AS debits,SUM(credit_balance) AS credits,
       SUM(debit_balance)=36195.00 AND SUM(credit_balance)=36195.00 AS expected
FROM public.bb_s4_trial_balance(DATE '2010-12-31');

SELECT 'post_closing_tb' AS check_name,
       SUM(debit_balance) AS debits,SUM(credit_balance) AS credits,
       SUM(debit_balance)=27295.00 AND SUM(credit_balance)=27295.00 AS expected
FROM public.bb_s4_post_closing_trial_balance(DATE '2010-04-30');

SELECT * FROM public.bb_s4_financial_summary(
 DATE '2010-04-01',DATE '2010-04-30');

SELECT * FROM public.bb_s4_retained_earnings(
 DATE '2010-04-01',DATE '2010-04-30');

-- April 2010 closing must still be posted. Never DELETE or UPDATE JE 35.
SELECT j.id,j.status,j.entry_kind,COUNT(l.id) AS posted_lines,
       SUM(l.debit) AS posted_debits,SUM(l.credit) AS posted_credits
FROM public.journal_entries j
JOIN public.ledger_entries l ON l.journal_entry_id=j.id
WHERE j.id=35
GROUP BY j.id,j.status,j.entry_kind;

-- If checking a later reporting period, the older April closing remains posted.
-- We do NOT retroactively reopen historical nominal accounts in later periods.
SELECT 'following_day_tb' AS check_name,
       SUM(debit_balance) AS debits,SUM(credit_balance) AS credits
FROM public.bb_s4_trial_balance(DATE '2010-05-01');

ROLLBACK;
