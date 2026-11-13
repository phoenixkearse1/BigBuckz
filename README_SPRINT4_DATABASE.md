# BigBuckz Sprint 4 — Database/Data-Access Handoff (Phoenix)

**Prepared for:** SWE 4713 Sprint 4 requirements 85–119. Based on `SupabaseBackup(1).zip` (November 13, 2026) and the live GitHub `main` structure checked November 13. This package contains **proposed implementation files**, not a claim that the live Supabase database has already been changed.

## Inventory and significant findings

- Database is PostgreSQL 17 on Supabase; existing Java 21 / Spring Boot project uses JDBC repositories.
- Backup: **46 accounts, 41 journals (31 approved, 4 rejected, 4 draft, 2 pending), 93 lines and 73 authoritative ledger entries**.
- Existing `journal_entries`, `journal_entry_lines`, `ledger_entries`, `journal_error_messages`, `journal_notification_outbox`, `journal_source_documents`, and approval/audit triggers already deliver most Sprint 3 mechanics. **They are reused, not replaced.**
- `ledger_postings` and `v_account_ledger` are legacy structures; the Sprint 3 backend actually uses `ledger_entries` + `v_bb_s3_ledger`. Financial statements MUST derive from `ledger_entries`.
- Existing S3 `bb_s3_on_status_change()` posts the ledger atomically at APPROVED; do not create a second S4 posting trigger.
- Accounting red flag from actual backup: `TestAccount` (account #1240000000) has a debit-only opening balance of **$100**. The offline recalculation yields trial debits **$28,895**, credits **$28,795**, and balance sheet difference **$100**. **Never automatically fabricate an offset account or silently zero it.** The team should decide whether this is demo-only and how to record an accounting-correct opening offset. The migration preserves it and reports the mismatch.

## Supplied files

| File | Function |
|---|---|
| `database/sprint4_adjustments_financial_reports.sql` | One transaction, additive/re-runnable schema migration; adjustment metadata, report views/functions, posting audit and DB error catalog |
| `database/sprint4_verification.sql` | Read-only queries for schema, posting integrity and all four statements |
| `database/sprint4_release_checks.sql` | GO/NO-GO posting integrity checks and the opening-balance diagnostic |
| `backend/src/main/java/com/bigbuckz/dto/Sprint4FinancialReportDtos.java` | Strongly typed projections for all reports/adjustment registers |
| `backend/src/main/java/com/bigbuckz/repository/Sprint4FinancialReportRepository.java` | Phoenix-owned direct database-to-backend JDBC layer, including adjustment draft creation |
| `tests/verify_sprint4_backup.py` | Offline Decimal-based backup reconciliation; **no database writes** |
| `tests/sprint4_postgres_fixture.sql` | Minimal clean PostgreSQL CI database fixture (no user/production data) |
| `tests/sprint4_postgres_assertions.sql` | SQL assertions for Trial Balance, Income Statement, Balance Sheet and retained earnings |
| `.github/workflows/sprint4-database-ci.yml` | PostgreSQL 17 CI: apply migration twice and run accounting/integrity assertions |
| `tests/sprint4_database_transactional_smoke.sql` | Transactional test that creates and approves an adjustment then **ROLLBACK**; use disposable/staging database |

## Deployment procedure (deliberately low-risk)

1. Keep the ZIP backup safely stored *outside the Git repository* (contains user data). Avoid screenshots/logs containing credentials or personal information.
2. Confirm hosted schema still matches the supplied backup. If anyone has modified S3 tables/functions since November 13, take a new backup and re-review; do **not** assume this migration fits a newer schema.
3. In a disposable restored PostgreSQL/Supabase database, execute `database/sprint4_adjustments_financial_reports.sql` once as an owner/admin. Inspect results and SQL errors. Run it again to confirm re-runnability.
4. The proposed GitHub Actions workflow runs a clean PostgreSQL 17 integration check; it validates migration execution and re-execution but does **not** restore a Supabase-auth/storage production environment. Run `database/sprint4_verification.sql` and `database/sprint4_release_checks.sql`. Run transactional smoke **only in development/staging**, never on the shared production instance.
5. Review the existing $100 opening imbalance separately: financial report flags may be false even when all new SQL functions are working exactly as intended.
6. With successful staging checks, apply the migration in a normal short controlled Supabase SQL Editor session. Commit the SQL files and Java data-access classes to a Sprint 4 branch, review PR and merge after checks.
7. Provide Jaymin with the repository DTO contract, the role restrictions required in the service/controller layer, and a new adjustment-specific endpoint. Provide Jay with the exact JSON field names. Ananya records evidence and updates SRS/SDD/SPMP/STS.

## Code/API integration contract for Jaymin (the remaining backend is not included)

- **Create adjusting draft:** Service calls `Sprint4FinancialReportRepository.createAdjustingDraft(date,description,authenticatedCreatorId)` within `@Transactional`; *never* accept a client-supplied creator ID.
- **Regular journals:** Existing `JournalRepository.createDraft` stays STANDARD by default. **Do not** change S3 to always create ADJUSTING.
- **Edit/submit/review adjustment:** Reuse existing `JournalService` and secured controller logic, but enforce `entry_kind='ADJUSTING'` for new S4-specific adjustment endpoints. Existing S3 status/approval/posting triggers perform final DB checks.
- **Manager reports:** Add **Manager**-authorized controller/service methods calling `trialBalance(asOf)`, `incomeStatement(from,to)`, `balanceSheet(asOf)`, `retainedEarnings(from,to)`, and `summary(from,to)`. Decide if the professor expects any other role to view reports; requirement 85 specifically names Manager.
- **Status/search:** `v_bb_s4_adjusting_journals` for adjustment status. `adjustingJournals(status,from,to,limit)` is provided; extend with account-name and amount search via existing S3 line/account join pattern in service as needed. S3 `JournalRepository` search currently does not filter journal kind.
- **Attachments:** Reuse Sprint 3 source-document upload/storage and MIME validation. Submitted journals are immutable under existing journal guards; enforce attachment lock in the service too.
- **Notification:** Use the existing outbox triggered on submission. Do not insert a second notification automatically for S4.
- **Permissions:** Validate role and active status on the server, independent of any front-end hiding. Prevent self-approval as the existing S3 service already does.
- **PDF/email/print:** Jaymin owns export/email orchestration; Jay owns UI. Phoenix only owns report data and automated tests.

## Report semantics (explicit accounting policy)

- **Trial Balance:** Debit/credit positions of *all* accounts as of a cutoff. Includes `initial_balance` converted from `normal_side`; total debits should equal total credits if opening balances and approved postings balance. No synthetic plug accounts.
- **Income Statement:** Period revenue (credits minus debits) minus expenses (debits minus credits) equals net income. No modification of the actual journal.
- **Retained Earnings:** Beginning balance includes prior cumulative earnings/distributions and existing RE ledger balance; current change is net income less dividends/drawings, plus direct RE account adjustments. This is a **non-closing** demonstration model.
- **Balance Sheet:** As-of assets (including contra-asset credits), liabilities and equity; show a synthetic *display-only* `Undistributed net income (unclosed)` row. No duplicated ledger rows or posting records.
- **Accounting periods:** Trial balance and balance sheet use an **as-of date** (`to` for a selected range). Income statement and retained earnings use **from/to**. There is no fiscal-year setting in the backup; therefore, prior income is treated as cumulative unclosed earnings. **If closing journal entries are added later, the reporting policy needs revision to avoid counting the same income twice.**
- **Opening balances:** The backup has one imbalanced initial balance of $100, and no supplied opening-balance effective dates. Current report functions count `initial_balance` as a pre-existing opening entry regardless of period. If the professor requires historical as-of reports before that balance existed, the group should model dated opening entries explicitly.
- **Security:** SQL functions have no browser permission; authentication and role checks must be imposed by the Spring service/controller. Avoid exposing functions through Supabase PostgREST with privileged tokens.

## Out-of-scope and next work

This package is **Phoenix's foundation sweep**. Jaymin still needs the service/controller authorization and report/adjustment endpoints, notification/export behavior; Jay needs UI; Ananya needs documents; Phoenix subsequently needs complete backend/API/Playwright automation after those endpoints exist. Sprint 4 is **not fully complete** just because the migration is applied.

## Definition of database DONE

- Migration succeeds twice on a staging copy with no duplicate objects or writes to Sprint 1–3 rows.
- Both `STANDARD` and `ADJUSTING` journals can be represented; adjustment kind is locked after draft.
- A pending adjustment has zero ledger rows; exactly one ledger posting per line appears on approval; a rejected adjustment posts none.
- Report rows reconcile to the approved ledger lines; the financial summary flags the preexisting $100 opening imbalance, not a fictitious balance.
- Existing Chart of Accounts, 10-digit account numbers, S3 journals, audit events, attachments, outbox and ledger navigation still work.
- All tests and reports are reproducible and linked to S4 requirements 85–119.
