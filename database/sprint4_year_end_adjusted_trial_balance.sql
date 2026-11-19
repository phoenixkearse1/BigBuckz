-- Apply after sprint4_preclosing_reporting_fix.sql, which classifies closing journals.
BEGIN;

CREATE OR REPLACE FUNCTION public.bb_s4_trial_balance(p_as_of date)
RETURNS TABLE (
 account_id bigint, account_number bigint, account_name varchar, category text,
 statement varchar, debit_balance numeric, credit_balance numeric
) LANGUAGE sql STABLE AS $$
 WITH cutoff AS (
   SELECT CASE
     WHEN EXTRACT(MONTH FROM p_as_of) = 12 AND EXTRACT(DAY FROM p_as_of) = 31
       THEN date_trunc('year', p_as_of::timestamp)::date
     ELSE p_as_of
   END AS closing_from
 ), closing_activity AS (
   -- The calendar year-end adjusted report excludes this year's closing
   -- transfers. Other dates retain the existing same-day adjustment.
   SELECT l.account_id, SUM(l.debit-l.credit) AS closing_delta
   FROM public.ledger_entries l
   JOIN public.bb_s4_closing_journals c ON c.journal_id=l.journal_entry_id
   CROSS JOIN cutoff
   WHERE l.transaction_date BETWEEN cutoff.closing_from AND p_as_of
   GROUP BY l.account_id
 ), adjusted AS (
   SELECT b.*, b.debit_positive_balance-COALESCE(c.closing_delta,0) AS adjusted_balance
   FROM public.bb_s4_account_balances(p_as_of) b
   LEFT JOIN closing_activity c ON c.account_id=b.account_id
 )
 SELECT b.account_id,b.account_number,b.account_name,b.category,b.statement,
        GREATEST(b.adjusted_balance,0)::numeric(20,2),
        GREATEST(-b.adjusted_balance,0)::numeric(20,2)
 FROM adjusted b
 ORDER BY b.account_number,b.account_id;
$$;

COMMIT;
