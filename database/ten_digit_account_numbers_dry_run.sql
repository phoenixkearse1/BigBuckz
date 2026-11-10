-- Professor feedback: migrate Chart of Accounts to exactly 10-digit account numbers.
-- Safe in-place conversion: existing 3-digit values keep their category prefix and
-- uniqueness by appending seven zeroes (100 -> 1000000000, 201 -> 2010000000).
-- Run once on the hosted PostgreSQL/Supabase database before deploying the matching backend.

BEGIN;
SET LOCAL lock_timeout = '10s';
SET LOCAL statement_timeout = '120s';
LOCK TABLE public.accounts, public.account_categories IN ACCESS EXCLUSIVE MODE;

-- Original production schema (2026-11-10) confirms four affected views.
-- Do not CASCADE; unexpected dependencies cause a full transaction rollback.
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM public.accounts a
        WHERE a.account_number NOT BETWEEN 100 AND 599
           OR left(a.account_number::text, 1) <> a.category_id::text
    ) THEN
        RAISE EXCEPTION 'Unexpected 3-digit account numbers or category assignments';
    END IF;
    IF (SELECT a.atttypid FROM pg_attribute a
        WHERE a.attrelid = 'public.accounts'::regclass
          AND a.attname = 'account_number' AND NOT a.attisdropped
    ) <> 'integer'::regtype THEN
        RAISE EXCEPTION 'Accounts already migrated or unexpected account_number type';
    END IF;
END $$;

DROP VIEW public.v_bb_s3_ledger;
DROP VIEW public.v_account_ledger;
DROP VIEW public.v_account_event_log;
DROP VIEW public.v_chart_of_accounts;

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

-- Recreate exact v_account_ledger SELECT from uploaded Supabase schema dump.
CREATE VIEW public.v_account_ledger AS
 SELECT "p"."id" AS "posting_id",
    "p"."account_id",
    "a"."account_number",
    "a"."account_name",
    "j"."id" AS "journal_entry_id",
    ('JE-'::"text" || ("j"."id")::"text") AS "post_reference",
    "j"."entry_date",
    COALESCE("l"."description", "j"."description") AS "description",
    "l"."line_number",
        CASE
            WHEN (("l"."side")::"text" = 'DEBIT'::"text") THEN "l"."amount"
            ELSE (0)::numeric
        END AS "debit",
        CASE
            WHEN (("l"."side")::"text" = 'CREDIT'::"text") THEN "l"."amount"
            ELSE (0)::numeric
        END AS "credit",
    (("a"."initial_balance" + "sum"(
        CASE
            WHEN (("l"."side")::"text" = ("a"."normal_side")::"text") THEN "l"."amount"
            ELSE (- "l"."amount")
        END) OVER (PARTITION BY "p"."account_id" ORDER BY "j"."entry_date", "j"."id", "l"."line_number", "l"."id" ROWS UNBOUNDED PRECEDING)))::numeric(15,2) AS "balance"
   FROM ((("public"."ledger_postings" "p"
     JOIN "public"."journal_entry_lines" "l" ON (("l"."id" = "p"."journal_entry_line_id")))
     JOIN "public"."journal_entries" "j" ON ((("j"."id" = "p"."journal_entry_id") AND (("j"."status")::"text" = 'APPROVED'::"text"))))
     JOIN "public"."accounts" "a" ON (("a"."id" = "p"."account_id")));

ALTER VIEW public.v_account_ledger OWNER TO postgres;
GRANT ALL ON TABLE public.v_account_ledger TO anon;
GRANT ALL ON TABLE public.v_account_ledger TO authenticated;
GRANT ALL ON TABLE public.v_account_ledger TO service_role;

-- Restore exported view permissions after DROP/CREATE.
ALTER VIEW public.v_bb_s3_ledger OWNER TO postgres;
REVOKE ALL ON TABLE public.v_bb_s3_ledger FROM anon, authenticated;
GRANT ALL ON TABLE public.v_bb_s3_ledger TO service_role;
ALTER VIEW public.v_account_event_log OWNER TO postgres;
GRANT ALL ON TABLE public.v_account_event_log TO anon;
GRANT ALL ON TABLE public.v_account_event_log TO authenticated;
GRANT ALL ON TABLE public.v_account_event_log TO service_role;
ALTER VIEW public.v_chart_of_accounts OWNER TO postgres;
GRANT ALL ON TABLE public.v_chart_of_accounts TO anon;
GRANT ALL ON TABLE public.v_chart_of_accounts TO authenticated;
GRANT ALL ON TABLE public.v_chart_of_accounts TO service_role;

DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM public.accounts
        WHERE account_number NOT BETWEEN 1000000000 AND 5999999999
          OR length(account_number::text) <> 10
          OR left(account_number::text, 1) <> category_id::text
    ) THEN
        RAISE EXCEPTION 'Account number conversion verification failed';
    END IF;
    IF (SELECT COUNT(*) FROM public.v_chart_of_accounts)
       <> (SELECT COUNT(*) FROM public.accounts) THEN
        RAISE EXCEPTION 'Chart of Accounts view count mismatch';
    END IF;
    PERFORM 1 FROM public.v_account_ledger LIMIT 1;
    PERFORM 1 FROM public.v_bb_s3_ledger LIMIT 1;
    PERFORM 1 FROM public.v_account_event_log LIMIT 1;
END $$;

-- DRY RUN: leave the production schema unchanged.
ROLLBACK;
