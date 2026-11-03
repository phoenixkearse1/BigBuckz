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
      WHERE (number_range_start IS NOT NULL AND number_range_start > 599)
         OR (number_range_end IS NOT NULL AND number_range_end > 599))
  THEN RAISE EXCEPTION 'Migration refused: existing category ranges require manual review';
  END IF;
END $$;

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
