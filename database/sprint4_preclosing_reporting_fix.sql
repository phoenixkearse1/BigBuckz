-- BigBuckz | April 2010 reporting reconciliation | 2026-11-19
-- Safe additive migration for the known approved closing JE #35.
-- Does not delete/update historical journal or ledger rows.
-- Distinguishes "adjusted / pre-closing" report on the closing date from
-- "post-closing" trial balance, while keeping the as-posted Balance Sheet.
BEGIN;
SET LOCAL lock_timeout = '5s';
SET LOCAL statement_timeout = '120s';
SET LOCAL search_path = public, pg_catalog;

DO $$
BEGIN
 IF to_regclass('public.ledger_entries') IS NULL OR
    to_regclass('public.journal_entries') IS NULL OR
    to_regclass('public.journal_entry_lines') IS NULL THEN
    RAISE EXCEPTION 'Required BigBuckz ledger/journal tables are absent';
 END IF;
END $$;

-- Sidecar classification, so an APPROVED journal is never rewritten and the
-- existing immutable entry_kind / posting trigger is not bypassed.
CREATE TABLE IF NOT EXISTS public.bb_s4_closing_journals (
 journal_id bigint PRIMARY KEY REFERENCES public.journal_entries(id) ON DELETE RESTRICT,
 classified_at timestamptz NOT NULL DEFAULT now(),
 classification_reason text NOT NULL
);
REVOKE ALL ON public.bb_s4_closing_journals FROM PUBLIC, anon, authenticated;

-- Fail closed if the expected historical closing entry has been edited,
-- deleted or replaced. This is NOT a heuristic based on a name alone.
DO $$
DECLARE v_count int; v_matches int; v_distinct int;
BEGIN
 IF NOT EXISTS (
   SELECT 1 FROM public.journal_entries
   WHERE id=35 AND entry_date=DATE '2010-04-30'
     AND status='APPROVED'
     AND description='SP 41720007944-1 CLOSING'
 ) THEN
   RAISE EXCEPTION 'Expected closing entry 35 is absent or differs; investigate before classification';
 END IF;

 SELECT count(*),count(DISTINCT (a.account_number,l.side,l.amount))
 INTO v_count,v_distinct
 FROM public.journal_entry_lines l
 JOIN public.accounts a ON a.id=l.account_id
 WHERE l.journal_entry_id=35;

 SELECT count(*) INTO v_matches
 FROM public.journal_entry_lines l
 JOIN public.accounts a ON a.id=l.account_id
 JOIN (VALUES
  (4000000000::bigint,'DEBIT'::text,13425.00::numeric),
  (5120000000::bigint,'CREDIT'::text,150.00::numeric),
  (5090000000::bigint,'CREDIT'::text,500.00::numeric),
  (5150000000::bigint,'CREDIT'::text,1500.00::numeric),
  (5180000000::bigint,'CREDIT'::text,980.00::numeric),
  (5070000000::bigint,'CREDIT'::text,5320.00::numeric),
  (5020000000::bigint,'CREDIT'::text,130.00::numeric),
  (5110000000::bigint,'CREDIT'::text,200.00::numeric),
  (5010000000::bigint,'CREDIT'::text,120.00::numeric),
  (3100000000::bigint,'CREDIT'::text,4525.00::numeric)
 ) expected(account_number,side,amount)
 ON expected.account_number=a.account_number
  AND expected.side=l.side AND expected.amount=l.amount
 WHERE l.journal_entry_id=35;

 IF v_count<>10 OR v_distinct<>10 OR v_matches<>10 THEN
   RAISE EXCEPTION 'Closing journal 35 lines mismatch fixture: count %, distinct %, matched %',v_count,v_distinct,v_matches;
 END IF;
 IF EXISTS (SELECT 1 FROM public.ledger_entries l
            WHERE l.journal_entry_id=35
            GROUP BY l.journal_entry_id HAVING count(*)<>10) OR
    (SELECT count(*) FROM public.ledger_entries WHERE journal_entry_id=35)<>10 THEN
   RAISE EXCEPTION 'Closing journal 35 must have precisely 10 ledger postings';
 END IF;
END $$;

INSERT INTO public.bb_s4_closing_journals(journal_id,classification_reason)
VALUES (35,'April 2010 Addams & Family solved-problem closing entry, verified against all 10 lines')
ON CONFLICT (journal_id) DO NOTHING;

-- The existing account_balances(date) remains the actual, post-closing
-- booked balance used by the Balance Sheet and the ledger.
-- For the Adjusted TB, reverse ONLY closings dated exactly p_as_of.
-- Earlier completed closings remain posted in balances for later periods.
CREATE OR REPLACE FUNCTION public.bb_s4_trial_balance(p_as_of date)
RETURNS TABLE (
 account_id bigint, account_number bigint, account_name varchar, category text,
 statement varchar, debit_balance numeric, credit_balance numeric
) LANGUAGE sql STABLE AS $$
 SELECT b.account_id,b.account_number,b.account_name,b.category,b.statement,
   GREATEST(b.debit_positive_balance-COALESCE(c.closing_delta,0),0)::numeric(20,2),
   GREATEST(-b.debit_positive_balance+COALESCE(c.closing_delta,0),0)::numeric(20,2)
 FROM public.bb_s4_account_balances(p_as_of) b
 LEFT JOIN LATERAL (
   SELECT SUM(l.debit-l.credit)::numeric(20,2) AS closing_delta
   FROM public.ledger_entries l
   JOIN public.bb_s4_closing_journals c ON c.journal_id=l.journal_entry_id
   WHERE l.account_id=b.account_id AND l.transaction_date=p_as_of
 ) c ON true
 ORDER BY b.account_number,b.account_id;
$$;

-- Explicit post-closing counterpart for the professor's different trial
-- balance checkpoint; never substitute this for the adjusted TB.
CREATE OR REPLACE FUNCTION public.bb_s4_post_closing_trial_balance(p_as_of date)
RETURNS TABLE (
 account_id bigint, account_number bigint, account_name varchar, category text,
 statement varchar, debit_balance numeric, credit_balance numeric
) LANGUAGE sql STABLE AS $$
 SELECT b.account_id,b.account_number,b.account_name,b.category,b.statement,
        GREATEST(b.debit_positive_balance,0)::numeric(20,2),
        GREATEST(-b.debit_positive_balance,0)::numeric(20,2)
 FROM public.bb_s4_account_balances(p_as_of) b
 ORDER BY b.account_number,b.account_id;
$$;

-- Period revenue and expense exclude approved closing JE transfers.
-- The closing journal stays posted for historical accounting/audit purposes.
CREATE OR REPLACE FUNCTION public.bb_s4_income_statement(p_from date,p_to date)
RETURNS TABLE (
 account_id bigint,account_number bigint,account_name varchar,
 category text,period_amount numeric
) LANGUAGE plpgsql STABLE AS $$
BEGIN
 PERFORM public.bb_s4_validate_period(p_from,p_to);
 RETURN QUERY
 SELECT a.id,a.account_number,a.account_name,c.category_name::text,
        (CASE WHEN c.category_name='Revenue' THEN
           COALESCE(SUM(l.credit-l.debit),0)
         ELSE COALESCE(SUM(l.debit-l.credit),0) END)::numeric(20,2)
 FROM public.accounts a
 JOIN public.account_categories c ON c.id=a.category_id
 LEFT JOIN public.ledger_entries l ON l.account_id=a.id
       AND l.transaction_date>=p_from AND l.transaction_date<=p_to
       AND NOT EXISTS (
         SELECT 1 FROM public.bb_s4_closing_journals cl
         WHERE cl.journal_id=l.journal_entry_id
       )
 WHERE c.category_name IN ('Revenue','Expense')
 GROUP BY a.id,a.account_number,a.account_name,c.category_name
 ORDER BY c.category_name DESC,a.account_number,a.id;
END $$;

-- Prior-period actual closures ARE in opening balances; the closing
-- transfer within the selected period is NOT an extra direct RE change.
-- Direct RE adjustments and distributions remain part of their normal category.
CREATE OR REPLACE FUNCTION public.bb_s4_retained_earnings(p_from date,p_to date)
RETURNS TABLE (
 beginning_retained_earnings numeric, period_revenue numeric,period_expenses numeric,
 net_income numeric,period_dividends numeric,direct_re_change numeric,
 ending_retained_earnings numeric
) LANGUAGE plpgsql STABLE AS $$
BEGIN
 PERFORM public.bb_s4_validate_period(p_from,p_to);
 RETURN QUERY
 WITH activity AS (
  SELECT a.id,a.normal_side,a.statement,c.category_name,
         (CASE WHEN a.normal_side='DEBIT' THEN a.initial_balance ELSE -a.initial_balance END)
             ::numeric(20,2) AS opening_debit_positive,
         COALESCE(SUM(CASE WHEN l.transaction_date < p_from THEN l.debit-l.credit ELSE 0 END),0)::numeric(20,2) AS prior_change,
         COALESCE(SUM(CASE WHEN l.transaction_date BETWEEN p_from AND p_to
                             AND cl.journal_id IS NULL THEN l.debit-l.credit ELSE 0 END),0)::numeric(20,2) AS current_change
  FROM public.accounts a JOIN public.account_categories c ON c.id=a.category_id
  LEFT JOIN public.ledger_entries l ON l.account_id=a.id AND l.transaction_date<=p_to
  LEFT JOIN public.bb_s4_closing_journals cl ON cl.journal_id=l.journal_entry_id
  GROUP BY a.id,a.normal_side,a.statement,c.category_name,a.initial_balance
 ), amount AS (
  SELECT
    COALESCE(SUM(CASE WHEN category_name='Revenue' THEN -(opening_debit_positive+prior_change)
                      WHEN category_name='Expense' THEN -(opening_debit_positive+prior_change)
                      WHEN category_name='Equity' AND statement='RE' THEN -(opening_debit_positive+prior_change)
                      ELSE 0 END),0)::numeric(20,2) AS beginning_re,
    COALESCE(SUM(CASE WHEN category_name='Revenue' THEN -current_change ELSE 0 END),0)::numeric(20,2) AS revenues,
    COALESCE(SUM(CASE WHEN category_name='Expense' THEN current_change ELSE 0 END),0)::numeric(20,2) AS expenses,
    COALESCE(SUM(CASE WHEN category_name='Equity' AND statement='RE' AND normal_side='DEBIT' THEN current_change ELSE 0 END),0)::numeric(20,2) AS distributions,
    COALESCE(SUM(CASE WHEN category_name='Equity' AND statement='RE' AND normal_side='CREDIT' THEN -current_change ELSE 0 END),0)::numeric(20,2) AS re_direct
  FROM activity
 )
 SELECT x.beginning_re,x.revenues,x.expenses,(x.revenues-x.expenses)::numeric(20,2),
        x.distributions,x.re_direct,
        (x.beginning_re+x.revenues-x.expenses-x.distributions+x.re_direct)::numeric(20,2)
 FROM amount x;
END $$;

REVOKE ALL ON FUNCTION public.bb_s4_post_closing_trial_balance(date) FROM PUBLIC,anon,authenticated;

-- Abort before commit if existing production values disagree with the exact
-- course exercise; rolling back protects the live environment from bad patches.
DO $$
DECLARE s record; re record; post numeric;
BEGIN
 SELECT * INTO s FROM public.bb_s4_financial_summary(DATE '2010-04-01',DATE '2010-04-30');
 SELECT * INTO re FROM public.bb_s4_retained_earnings(DATE '2010-04-01',DATE '2010-04-30');
 SELECT COALESCE(SUM(debit_balance),0) INTO post
 FROM public.bb_s4_post_closing_trial_balance(DATE '2010-04-30');
 IF s.trial_debits<>36195 OR s.trial_credits<>36195 OR
    s.revenue<>13425 OR s.expenses<>8900 OR s.net_income<>4525 OR
    s.assets<>26795 OR s.liabilities<>2020 OR s.equity<>24775 OR
    s.trial_difference<>0 OR s.balance_sheet_difference<>0 OR
    re.ending_retained_earnings<>4525 OR re.direct_re_change<>0 OR
    post<>27295 THEN
   RAISE EXCEPTION 'April 2010 accounting invariants failed: adjusted TB %, %, income %, RE %, postclose TB %',
     s.trial_debits,s.trial_credits,s.net_income,re.ending_retained_earnings,post;
 END IF;
END $$;
COMMIT;
