# Ten-digit Chart of Accounts migration — controlled rollout

**Professor confirmed ten digits** for BigBuckz account numbers, not three digits.

## New rule
- Exactly 10 decimal digits, first digit identifies category:
  - Asset: 1xxxxxxxxx
  - Liability: 2xxxxxxxxx
  - Equity: 3xxxxxxxxx
  - Revenue: 4xxxxxxxxx
  - Expense: 5xxxxxxxxx
- Existing account number `100` maps to `1000000000`; `517` maps to `5170000000` (multiply by 10,000,000).
- Account **IDs remain unchanged**. Ledger/journal foreign keys reference stable IDs, not account-number values.
- Use PostgreSQL **BIGINT** and Java **Long**: ten-digit values with leading 5 exceed signed INTEGER range.

## Safe deployment sequence — MUST NOT skip

1. Back up the live Supabase database, including accounts, account_categories, journals, postings, ledgers and audit history. Verify a restore path.
2. Pause account creation/editing and journal financial transactions (maintenance window).
3. Inspect existing account numbers and category ranges. This migration only accepts three-digit 100–599 original numbers; unexpected values abort.
4. Run `database/migrations/20261103_ten_digit_account_numbers.sql` **once**, manually, on the approved database. This transaction changes column types and numbers but **not account IDs, journal entries, approval state, or ledger balances**.
5. Run the verification queries at the end of that SQL file and confirm all account IDs have the expected ten-digit category prefix.
6. Deploy the updated Java backend and frontend together; do not deploy the changed frontend before the database and backend.
7. Verify the actual hosted application: Chart of Accounts listing, Add/Edit Account, search, reports, Account Details, account ledger, historical approved journals, all three roles, and read-only browser tests.
8. Resume traffic only after verification. Roll back with a **tested database backup and matching previous code**, not by blindly dividing numbers.

## Important limitations
- This change is a real migration, **not zero-padding a string in the browser**.
- The migration will intentionally fail if it sees unexpected numbers or if run twice; do not bypass those checks.
- Existing audit events retain their historic before/after JSON snapshots with three-digit numbers. That's intentional audit history. Event header current account numbers become ten-digit.
- Do not automatically rerun the Sprint 3 full accounting workflow. It already approved 28 permanent journal entries.
- The PR is not proof the hosted Supabase schema or live data has been migrated. GitHub Actions can test code on an isolated database; only manual verification of the migrated instance completes this task.
