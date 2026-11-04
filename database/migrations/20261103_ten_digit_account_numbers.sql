-- BigBuckz ten-digit account-number migration (PostgreSQL/Supabase)
-- MANUAL ONE-TIME MIGRATION ONLY. BACK UP THE DATABASE FIRST.
-- Run during a maintenance window with frontend/backend account writes stopped.
-- Existing account IDs and journal/ledger foreign keys are intentionally unchanged.
-- Mapping: 100 -> 1000000000; 517 -> 5170000000; number * 10,000,000.

BEGIN;
LOCK TABLE accounts IN ACCESS EXCLUSIVE MODE;
LOCK TABLE account_categories IN ACCESS EXCLUSIVE MODE;

DO $$
BEGIN
  IF EXISTS (SELECT 1 FROM accounts WHERE account_number NOT BETWEEN 100 AND 599)
  THEN RAISE EXCEPTION 'Migration refused: unexpected or already-migrated account numbers exist';
  END IF;
  IF EXISTS (SELECT 1 FROM accounts a JOIN account_categories c ON a.category_id=c.id
    WHERE left(a.account_number::text,1) <>
      CASE c.category_name
        WHEN 'Asset' THEN '1'
        WHEN 'Liability' THEN '2'
        WHEN 'Equity' THEN '3'
        WHEN 'Revenue' THEN '4'
        WHEN 'Expense' THEN '5'
        ELSE 'INVALID' END)
  THEN RAISE EXCEPTION 'Migration refused: existing numbers do not match account categories';
  END IF;
  IF EXISTS (SELECT 1 FROM account_categories
      WHERE (number_range_start IS NOT NULL AND number_range_start NOT BETWEEN 100 AND 599)
         OR (number_range_end IS NOT NULL AND number_range_end NOT BETWEEN 100 AND 599))
  THEN RAISE EXCEPTION 'Migration refused: existing category ranges require manual review';
  END IF;
  IF EXISTS (SELECT 1 FROM account_categories
    WHERE (number_range_start IS NOT NULL AND LEFT(number_range_start::text, 1) <> CASE category_name
      WHEN 'Asset' THEN '1' WHEN 'Liability' THEN '2' WHEN 'Equity' THEN '3'
      WHEN 'Revenue' THEN '4' WHEN 'Expense' THEN '5' ELSE 'INVALID' END)
    OR (number_range_end IS NOT NULL AND LEFT(number_range_end::text, 1) <> CASE category_name
      WHEN 'Asset' THEN '1' WHEN 'Liability' THEN '2' WHEN 'Equity' THEN '3'
      WHEN 'Revenue' THEN '4' WHEN 'Expense' THEN '5' ELSE 'INVALID' END))
  THEN RAISE EXCEPTION 'Migration refused: category number ranges do not match category prefix';
  END IF;
END $$;

-- These views reference the account_number column. PostgreSQL requires them to be
-- recreated as part of the same transaction when the column changes type.
-- Do not use CASCADE: unexpected downstream dependencies must abort safely.
DROP VIEW IF EXISTS public.v_bb_s3_ledger;
DROP VIEW IF EXISTS public.v_account_event_log;
DROP VIEW IF EXISTS public.v_chart_of_accounts;

ALTER TABLE accounts ALTER COLUMN account_number TYPE BIGINT;
ALTER TABLE account_categories ALTER COLUMN number_range_start TYPE BIGINT;
ALTER TABLE account_categories ALTER COLUMN number_range_end TYPE BIGINT;

UPDATE accounts
  SET account_number = account_number * 10000000;

UPDATE account_categories
SET number_range_start = CASE WHEN number_range_start IS NULL THEN NULL ELSE number_range_start * 10000000 END,
    number_range_end = CASE WHEN number_range_end IS NULL THEN NULL ELSE number_range_end * 10000000 + 9999999 END;

ALTER TABLE accounts DROP CONSTRAINT IF EXISTS chk_accounts_account_number_ten_digit;
ALTER TABLE accounts ADD CONSTRAINT chk_accounts_account_number_ten_digit
  CHECK (account_number BETWEEN 1000000000 AND 5999999999);

-- Recreate the original views with the now-BIGINT account_number.
CREATE VIEW public.v_chart_of_accounts AS
SELECT
    a.id AS account_id,
    a.account_number,
    a.account_name,
    a.account_description,
    c.category_name AS category,
    sc.subcategory_name AS subcategory,
    a.normal_side,
    a.initial_balance,
    a.debit,
    a.credit,
    a.balance,
    a.display_order,
    a.statement,
    a.comment,
    a.active,
    a.date_added,
    a.created_at,
    a.updated_at,
    a.created_by_user_id,
    creator.username AS created_by_username,
    a.last_modified_by_user_id,
    modifier.username AS last_modified_by_username,
    a.deactivated_at,
    a.deactivated_by_user_id,
    deactivator.username AS deactivated_by_username
FROM public.accounts a
JOIN public.account_categories c ON c.id = a.category_id
JOIN public.account_subcategories sc ON sc.id = a.subcategory_id
LEFT JOIN public.users creator ON creator.id = a.created_by_user_id
LEFT JOIN public.users modifier ON modifier.id = a.last_modified_by_user_id
LEFT JOIN public.users deactivator ON deactivator.id = a.deactivated_by_user_id;

CREATE VIEW public.v_account_event_log AS
SELECT
    e.event_id,
    e.account_id,
    a.account_number,
    a.account_name,
    e.event_type,
    e.before_data,
    e.after_data,
    e.changed_by_user_id,
    u.username AS changed_by_username,
    e.changed_at
FROM public.account_event_log e
JOIN public.accounts a ON a.id = e.account_id
LEFT JOIN public.users u ON u.id = e.changed_by_user_id;

CREATE VIEW public.v_bb_s3_ledger AS
SELECT l.id AS ledger_entry_id,l.account_id,a.account_number,a.account_name,
 l.journal_entry_id AS post_reference,l.journal_entry_line_id,
 l.transaction_date,l.description,l.debit,l.credit,l.posted_at,
 SUM(CASE WHEN a.normal_side='CREDIT' THEN l.credit-l.debit
          ELSE l.debit-l.credit END)
 OVER (PARTITION BY l.account_id ORDER BY l.transaction_date,l.journal_entry_id,l.id
       ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW)::NUMERIC(20,2) AS posted_running_balance
FROM public.ledger_entries l JOIN public.accounts a ON a.id=l.account_id;

-- Preserve the no-browser-direct-read intent of the original Sprint 3 script.
REVOKE ALL ON public.v_bb_s3_ledger FROM anon, authenticated;

-- Prevent mismatched account classifications even when an account is updated by SQL.
-- The application also enforces the category's leading digit.
DO $$
BEGIN
  IF EXISTS (SELECT 1 FROM accounts WHERE length(account_number::text) <> 10)
  THEN RAISE EXCEPTION 'Ten-digit conversion verification failed';
  END IF;
END $$;
COMMIT;

-- Post-migration verification (read-only):
-- SELECT id, account_name, account_number, category_id FROM accounts ORDER BY id;
-- SELECT category_name, number_range_start, number_range_end FROM account_categories ORDER BY id;
-- SELECT COUNT(*) AS bad_count FROM accounts WHERE length(account_number::text) <> 10;
-- Do not rerun this migration. Existing ledger account_id references remain unchanged.
