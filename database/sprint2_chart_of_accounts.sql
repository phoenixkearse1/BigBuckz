-- BigBuckz Sprint 2 - Chart of Accounts database objects
-- Target: PostgreSQL / Supabase
-- Requires Sprint 1 users table to already exist.

BEGIN;

CREATE TABLE IF NOT EXISTS account_categories (
    id SMALLSERIAL PRIMARY KEY,
    category_name VARCHAR(100) NOT NULL UNIQUE,
    default_normal_side VARCHAR(10),
    default_statement VARCHAR(10),
    number_range_start BIGINT,
    number_range_end BIGINT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_category_normal_side
        CHECK (
            default_normal_side IS NULL
            OR default_normal_side IN ('DEBIT', 'CREDIT')
        )
);

CREATE TABLE IF NOT EXISTS account_subcategories (
    id SMALLSERIAL PRIMARY KEY,
    category_id SMALLINT NOT NULL
        REFERENCES account_categories(id),
    subcategory_name VARCHAR(100) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_account_subcategory
        UNIQUE (category_id, subcategory_name)
);

CREATE TABLE IF NOT EXISTS accounts (
    id BIGSERIAL PRIMARY KEY,
    account_name VARCHAR(150) NOT NULL,
    account_number BIGINT NOT NULL,
    account_description VARCHAR(1000) NOT NULL,
    normal_side VARCHAR(10) NOT NULL,
    category_id SMALLINT NOT NULL
        REFERENCES account_categories(id),
    subcategory_id SMALLINT NOT NULL
        REFERENCES account_subcategories(id),
    initial_balance NUMERIC(15,2) NOT NULL DEFAULT 0.00,
    debit NUMERIC(15,2) NOT NULL DEFAULT 0.00,
    credit NUMERIC(15,2) NOT NULL DEFAULT 0.00,
    balance NUMERIC(15,2) NOT NULL DEFAULT 0.00,
    display_order INTEGER NOT NULL,
    statement VARCHAR(10) NOT NULL,
    comment VARCHAR(2000),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_by_user_id BIGINT NOT NULL REFERENCES users(id),
    last_modified_by_user_id BIGINT NOT NULL REFERENCES users(id),
    deactivated_by_user_id BIGINT REFERENCES users(id),
    date_added TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deactivated_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_accounts_account_number
        UNIQUE (account_number),
    CONSTRAINT chk_accounts_normal_side
        CHECK (normal_side IN ('DEBIT', 'CREDIT')),
    CONSTRAINT chk_accounts_display_order
        CHECK (display_order >= 0),
    CONSTRAINT chk_accounts_debit
        CHECK (debit >= 0),
    CONSTRAINT chk_accounts_credit
        CHECK (credit >= 0),
    CONSTRAINT chk_accounts_deactivation_data
        CHECK (
            (active = TRUE
                AND deactivated_at IS NULL
                AND deactivated_by_user_id IS NULL)
            OR
            (active = FALSE
                AND deactivated_at IS NOT NULL
                AND deactivated_by_user_id IS NOT NULL)
        )
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_accounts_name_ci
    ON accounts (LOWER(TRIM(account_name)));

CREATE TABLE IF NOT EXISTS account_event_log (
    event_id BIGSERIAL PRIMARY KEY,
    account_id BIGINT NOT NULL REFERENCES accounts(id),
    event_type VARCHAR(20) NOT NULL,
    before_data JSONB,
    after_data JSONB,
    changed_by_user_id BIGINT NOT NULL REFERENCES users(id),
    changed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_account_event_type
        CHECK (
            event_type IN (
                'CREATE',
                'UPDATE',
                'DEACTIVATE',
                'REACTIVATE'
            )
        )
);

CREATE INDEX IF NOT EXISTS idx_accounts_account_number
    ON accounts(account_number);
CREATE INDEX IF NOT EXISTS idx_accounts_category
    ON accounts(category_id);
CREATE INDEX IF NOT EXISTS idx_accounts_subcategory
    ON accounts(subcategory_id);
CREATE INDEX IF NOT EXISTS idx_accounts_active
    ON accounts(active);
CREATE INDEX IF NOT EXISTS idx_accounts_balance
    ON accounts(balance);
CREATE INDEX IF NOT EXISTS idx_accounts_display_order
    ON accounts(display_order);
CREATE INDEX IF NOT EXISTS idx_accounts_statement
    ON accounts(statement);
CREATE INDEX IF NOT EXISTS idx_accounts_created_by
    ON accounts(created_by_user_id);
CREATE INDEX IF NOT EXISTS idx_accounts_name_lower
    ON accounts(LOWER(account_name));
CREATE INDEX IF NOT EXISTS idx_account_event_log_account
    ON account_event_log(account_id);
CREATE INDEX IF NOT EXISTS idx_account_event_log_user
    ON account_event_log(changed_by_user_id);
CREATE INDEX IF NOT EXISTS idx_account_event_log_date
    ON account_event_log(changed_at);
CREATE INDEX IF NOT EXISTS idx_account_event_log_type
    ON account_event_log(event_type);

CREATE OR REPLACE FUNCTION set_account_updated_at()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    NEW.updated_at = CURRENT_TIMESTAMP;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_accounts_updated_at ON accounts;

CREATE TRIGGER trg_accounts_updated_at
BEFORE UPDATE ON accounts
FOR EACH ROW
EXECUTE FUNCTION set_account_updated_at();

CREATE OR REPLACE FUNCTION prevent_account_deactivation_with_balance()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    IF OLD.active = TRUE
       AND NEW.active = FALSE
       AND OLD.balance > 0
    THEN
        RAISE EXCEPTION
            'Account cannot be deactivated because its balance is greater than zero.';
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_prevent_account_deactivation ON accounts;

CREATE TRIGGER trg_prevent_account_deactivation
BEFORE UPDATE ON accounts
FOR EACH ROW
EXECUTE FUNCTION prevent_account_deactivation_with_balance();

CREATE OR REPLACE FUNCTION set_account_deactivation_fields()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    IF OLD.active = TRUE AND NEW.active = FALSE THEN
        NEW.deactivated_at = CURRENT_TIMESTAMP;
        NEW.deactivated_by_user_id = NEW.last_modified_by_user_id;
    END IF;

    IF OLD.active = FALSE AND NEW.active = TRUE THEN
        NEW.deactivated_at = NULL;
        NEW.deactivated_by_user_id = NULL;
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_account_deactivation_fields ON accounts;

CREATE TRIGGER trg_account_deactivation_fields
BEFORE UPDATE ON accounts
FOR EACH ROW
EXECUTE FUNCTION set_account_deactivation_fields();

CREATE OR REPLACE FUNCTION log_account_event()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    v_event_type VARCHAR(20);
    v_user_id BIGINT;
BEGIN
    IF TG_OP = 'INSERT' THEN
        v_event_type := 'CREATE';
        v_user_id := NEW.created_by_user_id;

        INSERT INTO account_event_log (
            account_id,
            event_type,
            before_data,
            after_data,
            changed_by_user_id
        )
        VALUES (
            NEW.id,
            v_event_type,
            NULL,
            to_jsonb(NEW),
            v_user_id
        );

        RETURN NEW;
    END IF;

    IF TG_OP = 'UPDATE' THEN
        v_user_id := NEW.last_modified_by_user_id;

        IF OLD.active = TRUE AND NEW.active = FALSE THEN
            v_event_type := 'DEACTIVATE';
        ELSIF OLD.active = FALSE AND NEW.active = TRUE THEN
            v_event_type := 'REACTIVATE';
        ELSE
            v_event_type := 'UPDATE';
        END IF;

        INSERT INTO account_event_log (
            account_id,
            event_type,
            before_data,
            after_data,
            changed_by_user_id
        )
        VALUES (
            NEW.id,
            v_event_type,
            to_jsonb(OLD),
            to_jsonb(NEW),
            v_user_id
        );

        RETURN NEW;
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_account_event_log ON accounts;

CREATE TRIGGER trg_account_event_log
AFTER INSERT OR UPDATE ON accounts
FOR EACH ROW
EXECUTE FUNCTION log_account_event();

INSERT INTO account_categories (
    category_name,
    default_normal_side,
    default_statement
)
VALUES
    ('Asset',     'DEBIT',  'BS', 1000000000, 1999999999),
    ('Liability', 'CREDIT', 'BS', 2000000000, 2999999999),
    ('Equity',    'CREDIT', 'BS', 3000000000, 3999999999),
    ('Revenue',   'CREDIT', 'IS', 4000000000, 4999999999),
    ('Expense',   'DEBIT',  'IS', 5000000000, 5999999999)
ON CONFLICT (category_name)
DO UPDATE SET
    default_normal_side = EXCLUDED.default_normal_side,
    default_statement = EXCLUDED.default_statement,\n    number_range_start = EXCLUDED.number_range_start,\n    number_range_end = EXCLUDED.number_range_end;

INSERT INTO account_subcategories (category_id, subcategory_name)
SELECT id, 'Current Assets'
FROM account_categories
WHERE category_name = 'Asset'
ON CONFLICT DO NOTHING;

INSERT INTO account_subcategories (category_id, subcategory_name)
SELECT id, 'Non-Current Assets'
FROM account_categories
WHERE category_name = 'Asset'
ON CONFLICT DO NOTHING;

INSERT INTO account_subcategories (category_id, subcategory_name)
SELECT id, 'Current Liabilities'
FROM account_categories
WHERE category_name = 'Liability'
ON CONFLICT DO NOTHING;

INSERT INTO account_subcategories (category_id, subcategory_name)
SELECT id, 'Long-Term Liabilities'
FROM account_categories
WHERE category_name = 'Liability'
ON CONFLICT DO NOTHING;

INSERT INTO account_subcategories (category_id, subcategory_name)
SELECT id, 'Owner Equity'
FROM account_categories
WHERE category_name = 'Equity'
ON CONFLICT DO NOTHING;

INSERT INTO account_subcategories (category_id, subcategory_name)
SELECT id, 'Operating Revenue'
FROM account_categories
WHERE category_name = 'Revenue'
ON CONFLICT DO NOTHING;

INSERT INTO account_subcategories (category_id, subcategory_name)
SELECT id, 'Operating Expense'
FROM account_categories
WHERE category_name = 'Expense'
ON CONFLICT DO NOTHING;

ALTER TABLE accounts
DROP CONSTRAINT IF EXISTS chk_accounts_account_number_positive;

ALTER TABLE accounts
ADD CONSTRAINT chk_accounts_account_number_positive
CHECK (account_number BETWEEN 1000000000 AND 5999999999);

ALTER TABLE accounts
DROP CONSTRAINT IF EXISTS chk_accounts_display_order_positive;

ALTER TABLE accounts
ADD CONSTRAINT chk_accounts_display_order_positive
CHECK (display_order > 0);

CREATE UNIQUE INDEX IF NOT EXISTS
uq_account_subcategories_id_category
ON account_subcategories(id, category_id);

ALTER TABLE accounts
DROP CONSTRAINT IF EXISTS fk_accounts_subcategory_category;

ALTER TABLE accounts
ADD CONSTRAINT fk_accounts_subcategory_category
FOREIGN KEY (subcategory_id, category_id)
REFERENCES account_subcategories(id, category_id);

DROP VIEW IF EXISTS v_account_event_log;
DROP VIEW IF EXISTS v_chart_of_accounts;

CREATE VIEW v_chart_of_accounts AS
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
FROM accounts a
JOIN account_categories c
    ON c.id = a.category_id
JOIN account_subcategories sc
    ON sc.id = a.subcategory_id
LEFT JOIN users creator
    ON creator.id = a.created_by_user_id
LEFT JOIN users modifier
    ON modifier.id = a.last_modified_by_user_id
LEFT JOIN users deactivator
    ON deactivator.id = a.deactivated_by_user_id;

CREATE VIEW v_account_event_log AS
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
FROM account_event_log e
JOIN accounts a
    ON a.id = e.account_id
LEFT JOIN users u
    ON u.id = e.changed_by_user_id;

COMMIT;

-- Intentionally not hard-coded until professor clarification:
-- 1. Account number starting values/ranges.
-- 2. Final display-order convention.
-- 3. Required starter Chart of Accounts list.
