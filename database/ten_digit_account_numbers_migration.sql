-- Professor feedback: migrate Chart of Accounts to exactly 10-digit account numbers.
-- Safe in-place conversion: existing 3-digit values keep their category prefix and
-- uniqueness by appending seven zeroes (100 -> 1000000000, 201 -> 2010000000).
-- Run once on the hosted PostgreSQL/Supabase database before deploying the matching backend.

BEGIN;

DROP VIEW IF EXISTS public.v_bb_s3_ledger;
DROP VIEW IF EXISTS public.v_account_event_log;
DROP VIEW IF EXISTS public.v_chart_of_accounts;

ALTER TABLE public.account_categories
    ALTER COLUMN number_range_start TYPE BIGINT USING number_range_start::BIGINT,
    ALTER COLUMN number_range_end TYPE BIGINT USING number_range_end::BIGINT;

ALTER TABLE public.accounts
    ALTER COLUMN account_number TYPE BIGINT
    USING (
        CASE
            WHEN account_number BETWEEN 100 AND 599 THEN account_number::BIGINT * 10000000
            ELSE account_number::BIGINT
        END
    );

ALTER TABLE public.accounts
    DROP CONSTRAINT IF EXISTS chk_accounts_account_number_positive;
ALTER TABLE public.accounts
    DROP CONSTRAINT IF EXISTS chk_accounts_account_number_10_digits;

ALTER TABLE public.accounts
    ADD CONSTRAINT chk_accounts_account_number_10_digits
    CHECK (account_number BETWEEN 1000000000 AND 5999999999);

UPDATE public.account_categories
SET number_range_start = CASE category_name
        WHEN 'Asset' THEN 1000000000
        WHEN 'Liability' THEN 2000000000
        WHEN 'Equity' THEN 3000000000
        WHEN 'Revenue' THEN 4000000000
        WHEN 'Expense' THEN 5000000000
        ELSE number_range_start
    END,
    number_range_end = CASE category_name
        WHEN 'Asset' THEN 1999999999
        WHEN 'Liability' THEN 2999999999
        WHEN 'Equity' THEN 3999999999
        WHEN 'Revenue' THEN 4999999999
        WHEN 'Expense' THEN 5999999999
        ELSE number_range_end
    END;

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

REVOKE ALL ON public.v_bb_s3_ledger FROM anon,authenticated;

COMMIT;
