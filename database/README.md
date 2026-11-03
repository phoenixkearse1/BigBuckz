# Database

PostgreSQL scripts for BigBuckz. Primary schema/persistence owner: Phoenix Kearse.

- `schema.sql` / `seed.sql` — existing application foundation and seed data.
- `error_messages.sql` — supporting error-message SQL.
- `sprint2_chart_of_accounts.sql` — account/category/subcategory tables, account views,
  constraints and trigger-based event logging. Includes category/subcategory defaults,
  not the 22 required starter account rows.

Sprint 2 account constraints include unique numbers, case/trim-normalized unique names,
positive numbers/order, monetary columns, category/subcategory relationships, and
positive-balance deactivation protection. Triggers record attributed before/after values
with unique event IDs. Category-prefix validation is implemented in the application;
no fixed-length or prefix constraint was added to the shared schema in this work.

The team manually enters starter accounts through the UI with initial 50-point spacing.
Automatic provisioning is not required. No journal/posting schema is required merely to
support account-to-ledger navigation. Keep account number and display order separate.

Do not execute these scripts, migrations, cleanup, or fixture writes against shared
Supabase without approval. Existing scripts contain schema-changing statements; their
presence is not permission to run them. Never commit credentials or sensitive real data.

The [test instructions](../tests/README.md) runs the actual account SQL
in unique schemas inside an explicitly disposable loopback database. Current local
verification includes 42 PostgreSQL cases; it does not prove the deployed schema/data
matches this branch. Coordinate shared schema/persistence verification with Phoenix.

## Professor-confirmed ten-digit account numbers

Account numbers now require ten digits (category prefix 1-5 followed by nine digits). The baseline schema uses BIGINT, and existing databases require the **manual** migration `migrations/20261103_ten_digit_account_numbers.sql` before deploying the backend/frontend update. See [controlled rollout](../docs/ten-digit-account-number-migration.md). Account IDs and ledger foreign keys do not change.
