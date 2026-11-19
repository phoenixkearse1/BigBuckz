-- BigBuckz | selectable adjusted vs post-closing trial balances | 2026-11-19
-- Adds a read-only reporting projection. NO changes to journals, accounts, or postings.
-- Run BEFORE deploying the backend that invokes this function; already-existing
-- summary and bb_s4_trial_balance(date) behavior stays unchanged.
BEGIN;
SET LOCAL lock_timeout='5s';
SET LOCAL statement_timeout='120s';

CREATE OR REPLACE FUNCTION public.bb_s4_trial_balance_stage(p_as_of date, p_stage text)
RETURNS TABLE (
 account_id bigint, account_number bigint, account_name varchar, category text,
 statement varchar, debit_balance numeric, credit_balance numeric
) LANGUAGE plpgsql STABLE AS $$
DECLARE v_stage text;
BEGIN
 IF p_as_of IS NULL THEN RAISE EXCEPTION 'Trial balance date is required'; END IF;
 v_stage := lower(trim(coalesce(p_stage,'')));
 IF v_stage NOT IN ('adjusted','post-closing') THEN
   RAISE EXCEPTION 'Invalid trial balance stage: expected adjusted or post-closing';
 END IF;
 RETURN QUERY
 WITH closing_movements AS (
   SELECT l.account_id, SUM(l.debit-l.credit)::numeric(20,2) AS delta
   FROM public.ledger_entries l
   JOIN public.bb_s4_closing_journals c ON c.journal_id=l.journal_entry_id
   -- Exclude only current-calendar-year closings in the selected adjusted
   -- report. Closings in prior years remain posted as opening balances.
   -- For post-closing reports, subtract nothing.
   WHERE v_stage='adjusted'
     AND l.transaction_date BETWEEN date_trunc('year',p_as_of)::date AND p_as_of
   GROUP BY l.account_id
 )
 SELECT b.account_id,b.account_number,b.account_name,b.category,b.statement,
        GREATEST(b.debit_positive_balance - coalesce(c.delta,0),0)::numeric(20,2),
        GREATEST(-b.debit_positive_balance + coalesce(c.delta,0),0)::numeric(20,2)
 FROM public.bb_s4_account_balances(p_as_of) b
 LEFT JOIN closing_movements c ON c.account_id=b.account_id
 ORDER BY b.account_number,b.account_id;
END $$;

REVOKE ALL ON FUNCTION public.bb_s4_trial_balance_stage(date,text)
 FROM PUBLIC,anon,authenticated;

-- Guard the April 2010 professor fixture and the mislabeled December checkpoint.
-- The historical closing JE #35 must remain APPROVED, posted and classified.
DO $$
DECLARE d numeric; c numeric; n bigint;
BEGIN
 IF NOT EXISTS (
  SELECT 1 FROM public.bb_s4_closing_journals x
  JOIN public.journal_entries j ON j.id=x.journal_id
  WHERE j.id=35 AND j.status='APPROVED' AND j.entry_date=DATE '2010-04-30'
 ) THEN RAISE EXCEPTION 'Original closing JE #35 was not found: abort'; END IF;

 SELECT sum(debit_balance),sum(credit_balance) INTO d,c
 FROM public.bb_s4_trial_balance_stage(DATE '2010-12-31','adjusted');
 IF d<>36195 OR c<>36195 THEN
    RAISE EXCEPTION 'Dec 31 adjusted totals unexpected: %, %', d,c;
 END IF;
 SELECT sum(debit_balance),sum(credit_balance) INTO d,c
 FROM public.bb_s4_trial_balance_stage(DATE '2010-12-31','post-closing');
 IF d<>27295 OR c<>27295 THEN
    RAISE EXCEPTION 'Dec 31 post-closing totals unexpected: %, %',d,c;
 END IF;
 SELECT sum(debit_balance),sum(credit_balance) INTO d,c
 FROM public.bb_s4_trial_balance_stage(DATE '2010-04-30','adjusted');
 IF d<>36195 OR c<>36195 THEN
    RAISE EXCEPTION 'Apr 30 adjusted totals changed: %, %',d,c;
 END IF;
 -- A 2010 closing must remain effective in a 2011 adjusted report.
 SELECT sum(debit_balance) INTO d
 FROM public.bb_s4_trial_balance_stage(DATE '2011-01-01','adjusted');
 SELECT sum(debit_balance) INTO c
 FROM public.bb_s4_trial_balance_stage(DATE '2011-01-01','post-closing');
 IF d IS DISTINCT FROM c THEN
    RAISE EXCEPTION 'Prior-year closings were incorrectly reversed: %, %',d,c;
 END IF;
 SELECT count(*) INTO n FROM public.journal_entries;
 IF n<>28 THEN RAISE EXCEPTION 'Unexpected journal count %',n; END IF;
END $$;
COMMIT;

-- Read-only verification after SUCCESS:
-- SELECT sum(debit_balance),sum(credit_balance) FROM public.bb_s4_trial_balance_stage('2010-12-31','adjusted');
-- SELECT sum(debit_balance),sum(credit_balance) FROM public.bb_s4_trial_balance_stage('2010-12-31','post-closing');
