-- BigBuckz Sprint 4 | migration 2026-11-13 | PostgreSQL 17 / Supabase
-- Foundation-only work owned by Phoenix: schema, data access and report computation.
-- Source: November 13 SupabaseBackup(1).zip, schema.sql + data.sql.
-- NO DROP/TRUNCATE/DELETE, NO live account balance updates, no sample journal inserts.
-- Must be executed using a trusted backend/DB admin session after a verified backup.
-- All report calculations use authoritative public.ledger_entries (not legacy ledger_postings).
-- The chart of accounts and existing journal service contract are retained.
BEGIN;
SET LOCAL lock_timeout = '5s';
SET LOCAL statement_timeout = '120s';
SET LOCAL search_path = public, pg_catalog;

DO $$
DECLARE v_missing text;
BEGIN
  SELECT string_agg(x.name, ', ') INTO v_missing
  FROM (VALUES ('accounts'),('account_categories'),('journal_entries'),
               ('journal_entry_lines'),('ledger_entries'),('journal_error_messages')) AS x(name)
  WHERE to_regclass('public.' || x.name) IS NULL;
  IF v_missing IS NOT NULL THEN
    RAISE EXCEPTION 'S4 prerequisite tables missing: %', v_missing;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.columns
      WHERE table_schema='public' AND table_name='journal_entries' AND column_name='status')
    OR NOT EXISTS (SELECT 1 FROM information_schema.columns
      WHERE table_schema='public' AND table_name='ledger_entries' AND column_name='journal_entry_line_id') THEN
    RAISE EXCEPTION 'Unsupported journal/ledger schema: compare November 13 backup before applying S4';
  END IF;
END $$;

-- Explicitly separate regular journals (existing rows) from adjustments. This is metadata,
-- not a second posting mechanism: S3 approval trigger already posts either kind atomically.
ALTER TABLE public.journal_entries
  ADD COLUMN IF NOT EXISTS entry_kind varchar(12) NOT NULL DEFAULT 'STANDARD';
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid='public.journal_entries'::regclass
                                      AND conname='bb_s4_entry_kind_check') THEN
    ALTER TABLE public.journal_entries ADD CONSTRAINT bb_s4_entry_kind_check
      CHECK (entry_kind IN ('STANDARD','ADJUSTING'));
  END IF;
END $$;
CREATE INDEX IF NOT EXISTS idx_bb_s4_journal_kind_status_date
  ON public.journal_entries(entry_kind, status, entry_date DESC, id DESC);

CREATE OR REPLACE FUNCTION public.bb_s4_guard_journal_kind()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF TG_OP='UPDATE' AND NEW.entry_kind IS DISTINCT FROM OLD.entry_kind THEN
    IF OLD.status <> 'DRAFT' OR NEW.status <> 'DRAFT' THEN
      RAISE EXCEPTION 'S4J001: Entry type cannot change after draft status';
    END IF;
  END IF;
  RETURN NEW;
END $$;
DROP TRIGGER IF EXISTS trg_bb_s4_guard_journal_kind ON public.journal_entries;
CREATE TRIGGER trg_bb_s4_guard_journal_kind
  BEFORE UPDATE ON public.journal_entries
  FOR EACH ROW EXECUTE FUNCTION public.bb_s4_guard_journal_kind();

-- Reuse the established S3 database-backed error mechanism.
INSERT INTO public.journal_error_messages(error_code, message, active) VALUES
 ('S4J001','Entry type cannot be changed after submission.',true),
 ('S4J002','Adjustment requires an active account from the Chart of Accounts.',true),
 ('S4J003','An adjusting entry needs at least one debit and one credit.',true),
 ('S4J004','Adjusting entry debit and credit totals must match.',true),
 ('S4J005','Only submitted adjusting entries can be approved or rejected.',true),
 ('S4J006','An adjusting entry cannot be deleted after submission.',true),
 ('S4R001','Start date must be on or before end date.',true),
 ('S4R002','Report data is not balanced. Review opening balances and journal postings.',true)
ON CONFLICT (error_code) DO UPDATE SET message=EXCLUDED.message, active=true;

-- Read-only adjustment register. Existing S3 v_bb_s3_journal_totals columns remain unchanged.
CREATE OR REPLACE VIEW public.v_bb_s4_adjusting_journals AS
SELECT t.* FROM public.v_bb_s3_journal_totals t
JOIN public.journal_entries j ON j.id=t.journal_entry_id
WHERE j.entry_kind='ADJUSTING';

-- Validation helper used by all date range reports. A single-date as-of report uses p_to.
CREATE OR REPLACE FUNCTION public.bb_s4_validate_period(p_from date, p_to date)
RETURNS void LANGUAGE plpgsql IMMUTABLE AS $$
BEGIN
 IF p_from IS NULL OR p_to IS NULL OR p_from > p_to THEN
   RAISE EXCEPTION 'S4R001: Invalid or missing report date range';
 END IF;
END $$;

-- Debit-positive signed accounting balance = opening balance converted from normal-side
-- notation + all approved ledger entries through the requested as-of date.
-- This is safer than accounts.balance (which is not posted by S3) and ledger_postings
-- (legacy mechanism, not used in S3). Includes inactive accounts for historical accuracy.
CREATE OR REPLACE FUNCTION public.bb_s4_account_balances(p_as_of date)
RETURNS TABLE (
 account_id bigint, account_number bigint, account_name varchar,
 category text, statement varchar, normal_side varchar, display_order integer,
 opening_balance numeric, posted_debits numeric, posted_credits numeric,
 debit_positive_balance numeric
) LANGUAGE plpgsql STABLE AS $$
BEGIN
 IF p_as_of IS NULL THEN RAISE EXCEPTION 'S4R001: Report as-of date required'; END IF;
 RETURN QUERY
 SELECT a.id, a.account_number, a.account_name,
        c.category_name::text, a.statement, a.normal_side, a.display_order,
        a.initial_balance::numeric(20,2),
        COALESCE(SUM(l.debit),0)::numeric(20,2),
        COALESCE(SUM(l.credit),0)::numeric(20,2),
        ((CASE WHEN a.normal_side='DEBIT' THEN a.initial_balance
               ELSE -a.initial_balance END)
          + COALESCE(SUM(l.debit-l.credit),0))::numeric(20,2)
 FROM public.accounts a
 JOIN public.account_categories c ON c.id=a.category_id
 LEFT JOIN public.ledger_entries l ON l.account_id=a.id AND l.transaction_date<=p_as_of
 GROUP BY a.id,a.account_number,a.account_name,c.category_name,a.statement,
          a.normal_side,a.display_order,a.initial_balance;
END $$;

CREATE OR REPLACE FUNCTION public.bb_s4_trial_balance(p_as_of date)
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

-- Income Statement: period activity only, no fictitious closing journal or double posting.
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
 WHERE c.category_name IN ('Revenue','Expense')
 GROUP BY a.id,a.account_number,a.account_name,c.category_name
 ORDER BY c.category_name DESC,a.account_number,a.id;
END $$;

-- Retained earnings tracks pre-period accumulated profit, income during the period,
-- declared dividends/drawings and direct RE adjustments. No closing-entry feature
-- is introduced here; see deployment README for the no-double-count closing policy.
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
         COALESCE(SUM(CASE WHEN l.transaction_date BETWEEN p_from AND p_to THEN l.debit-l.credit ELSE 0 END),0)::numeric(20,2) AS current_change
  FROM public.accounts a JOIN public.account_categories c ON c.id=a.category_id
  LEFT JOIN public.ledger_entries l ON l.account_id=a.id AND l.transaction_date<=p_to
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

-- Balance Sheet includes the unclosed net result of all Revenue/Expense activity.
-- An accountant should not post additional closing entries without adjusting the
-- retained-earnings calculation policy; otherwise net income may be double counted.
CREATE OR REPLACE FUNCTION public.bb_s4_balance_sheet(p_as_of date)
RETURNS TABLE (
 section text,account_id bigint,account_number bigint,account_name text,
 amount numeric
) LANGUAGE plpgsql STABLE AS $$
BEGIN
 IF p_as_of IS NULL THEN RAISE EXCEPTION 'S4R001: Report as-of date required'; END IF;
 RETURN QUERY
 WITH base AS (
 SELECT b.category,b.account_id,b.account_number,b.account_name,
        CASE WHEN b.category='Asset' THEN b.debit_positive_balance
             ELSE -b.debit_positive_balance END AS value
 FROM public.bb_s4_account_balances(p_as_of) b
 WHERE b.category IN ('Asset','Liability','Equity')
 ), income AS (
 SELECT COALESCE(SUM(CASE WHEN b.category='Revenue' THEN -b.debit_positive_balance
                           WHEN b.category='Expense' THEN -b.debit_positive_balance
                           ELSE 0 END),0)::numeric(20,2) AS net_income
 FROM public.bb_s4_account_balances(p_as_of) b
 )
 SELECT upper(base.category)::text,base.account_id,base.account_number,
        base.account_name::text,base.value::numeric(20,2)
 FROM base
 UNION ALL
 SELECT 'EQUITY'::text,NULL::bigint,NULL::bigint,'Undistributed net income (unclosed)'::text,
        income.net_income FROM income;
END $$;

-- One source for summary/status widgets and backend reconciliation checks.
CREATE OR REPLACE FUNCTION public.bb_s4_financial_summary(p_from date,p_to date)
RETURNS TABLE (
 report_from date,report_to date,trial_debits numeric,trial_credits numeric,
 trial_difference numeric,revenue numeric,expenses numeric,net_income numeric,
 beginning_retained_earnings numeric,dividends numeric,ending_retained_earnings numeric,
 assets numeric,liabilities numeric,equity numeric,balance_sheet_difference numeric,
 is_trial_balanced boolean,is_balance_sheet_balanced boolean
) LANGUAGE plpgsql STABLE AS $$
BEGIN
 PERFORM public.bb_s4_validate_period(p_from,p_to);
 RETURN QUERY
 WITH tb AS (
  SELECT COALESCE(SUM(debit_balance),0)::numeric(20,2) AS debits,
         COALESCE(SUM(credit_balance),0)::numeric(20,2) AS credits
  FROM public.bb_s4_trial_balance(p_to)
 ), re AS (SELECT * FROM public.bb_s4_retained_earnings(p_from,p_to)),
 bs AS (
  SELECT COALESCE(SUM(amount) FILTER (WHERE section='ASSET'),0)::numeric(20,2) AS a,
         COALESCE(SUM(amount) FILTER (WHERE section='LIABILITY'),0)::numeric(20,2) AS l,
         COALESCE(SUM(amount) FILTER (WHERE section='EQUITY'),0)::numeric(20,2) AS e
  FROM public.bb_s4_balance_sheet(p_to)
 )
 SELECT p_from,p_to,tb.debits,tb.credits,(tb.debits-tb.credits)::numeric(20,2),
        re.period_revenue,re.period_expenses,re.net_income,re.beginning_retained_earnings,
        re.period_dividends,re.ending_retained_earnings,bs.a,bs.l,bs.e,
        (bs.a-bs.l-bs.e)::numeric(20,2),
        (tb.debits=tb.credits),(bs.a=bs.l+bs.e)
 FROM tb CROSS JOIN re CROSS JOIN bs;
END $$;

-- Evidence view: expected approved journal lines versus rows actually posted.
CREATE OR REPLACE VIEW public.v_bb_s4_posting_audit AS
SELECT j.id AS journal_id,j.entry_kind,j.status,
       COUNT(DISTINCT l.id) AS journal_line_count,
       COUNT(DISTINCT p.journal_entry_line_id) AS posted_line_count,
       COALESCE(SUM(l.amount) FILTER (WHERE l.side='DEBIT'),0)::numeric(20,2) AS journal_debits,
       COALESCE(SUM(l.amount) FILTER (WHERE l.side='CREDIT'),0)::numeric(20,2) AS journal_credits,
       COUNT(p.id) AS ledger_row_count
FROM public.journal_entries j
LEFT JOIN public.journal_entry_lines l ON l.journal_entry_id=j.id
LEFT JOIN public.ledger_entries p ON p.journal_entry_line_id=l.id
GROUP BY j.id,j.entry_kind,j.status;

-- Frontends cannot access database objects directly; application backend uses JDBC.
REVOKE ALL ON public.v_bb_s4_adjusting_journals,public.v_bb_s4_posting_audit
 FROM anon,authenticated;
REVOKE ALL ON FUNCTION public.bb_s4_account_balances(date),
 public.bb_s4_trial_balance(date),public.bb_s4_income_statement(date,date),
 public.bb_s4_retained_earnings(date,date),public.bb_s4_balance_sheet(date),
 public.bb_s4_financial_summary(date,date),public.bb_s4_validate_period(date,date)
 FROM PUBLIC,anon,authenticated;
COMMIT;
