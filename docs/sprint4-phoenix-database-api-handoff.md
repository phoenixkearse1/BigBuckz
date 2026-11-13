# Sprint 4 — Phoenix database-to-backend integration handoff

**Status:** Implemented on draft PR #67; the user already applied the Sprint 4 SQL migration to live Supabase, and supplied successful migration/verification screenshots on November 13, 2026. This branch is **not yet merged or deployed to Render**. Do not confuse live SQL deployment with the backend code deployment.

## Ownership and architecture

- Phoenix owns the PostgreSQL schema/migration, report SQL functions, JDBC repositories/DTOs, Spring read-only integration layer, secure adjusting-draft data access, and automated tests.
- Jaymin owns the remaining adjusting-journal business process, approval/notification/export/email/report formatting and any additional backend composition.
- Jay Jalla owns the UI, PDF/print/email buttons, selection/date filters, and workflow presentation.
- Ananya owns SRS/SDD/SPMP/STS, diagrams, traceability, release notes and demo evidence.
- S3's existing journal service, journal posting trigger, source-document handling and notification outbox **remain authoritative**. No duplicate ledger posting, no direct frontend-to-Supabase privileged access.

## Live database verification supplied by Phoenix

- SQL migration completed successfully (Supabase SQL Editor output: "Success. No rows returned").
- Sprint 4 verification/release checks returned results and no reported integrity exception.
- Initially, account ID 58 TestAccount #1240000000 had a $100 one-sided debit opening balance and no journal lines or ledger entries.
- Phoenix changed that specific test opening balance from $100 to $0; date range 2026-01-01 through 2026-11-13 then returned trial debits $28,795, trial credits $28,795 and difference $0. Net income remains -$600.
- These are production SQL results, **not** proof of complete hosted API or all end-to-end business use cases.

## JDBC ownership (what is completed)

- `JournalRepository.createAdjustingDraft(request, authenticatedCreatorId)` inserts `entry_kind='ADJUSTING'` into the existing journal header.
- `JournalRepository.searchAdjusting(status, from, to, accountName, amount, limit, offset)` queries `v_bb_s4_adjusting_journals` using S3's existing journal total projection.
- `JournalService.createAdjusting` and `JournalService.searchAdjusting` reuse existing identity/authorization/date/status validation and audit setup.
- `Sprint4FinancialReportRepository` maps the four SQL statement functions and summary to typed DTOs. It does **not** implement business calculations in Java.
- `Sprint4FinancialReportService` verifies active Manager role, validates dates and wraps report data operations in a read-only repeatable-read transaction.
- `SecurityConfig` enforces Manager-only finance report GETs and existing journal CSRF protection remains in place.
- The S3 journal error handler also applies to Sprint 4 finance endpoints; database-backed catalog messages remain the source of user-facing errors.
- Existing ledger DTO/repository 10-digit account numbers use Java `long` rather than overflowing `int`.

## JSON endpoint contract

| Method | Endpoint | Roles | Description |
|---|---|---|---|
| GET | `/api/reports/financial/trial-balance?asOf=2026-11-13` | Manager | Account debit/credit positions as of date |
| GET | `/api/reports/financial/income-statement?from=2026-01-01&to=2026-11-13` | Manager | Period revenue/expenses and amounts by account |
| GET | `/api/reports/financial/balance-sheet?asOf=2026-11-13` | Manager | Assets, liabilities, equity including unclosed income |
| GET | `/api/reports/financial/retained-earnings?from=2026-01-01&to=2026-11-13` | Manager | Beginning RE, revenue, expenses, dividends, ending RE |
| GET | `/api/reports/financial/summary?from=2026-01-01&to=2026-11-13` | Manager | Aggregates and reconciliation flags |
| GET | `/api/journals/adjustments?status=PENDING&from=2026-01-01&to=2026-11-13&accountName=Cash&amount=100.00&limit=100&offset=0` | Admin / Manager / Accountant | Adjustment-only register with optional filters |
| POST | `/api/journals/adjustments` | Manager / Accountant | Create a **DRAFT** adjustment; reuse S3 journal line/submit/review routes afterwards |

`POST /api/journals/adjustments` example JSON:
```json
{"entryDate":"2026-11-13","description":"Accrued expense adjustment"}
```

The authenticated session supplies creator identity; a client-supplied `createdByUserId` is ignored, never trusted. The API returns the existing `JournalDetailResponse` shape. To add debit/credit lines, attachments, submit, approve or reject, use the already secured S3 `/api/journals/{id}` family. The database retains `entry_kind='ADJUSTING'`, but the generic S3 detail response does not currently include that field; the adjustment register filters by it.

Financial summary JSON contains `reportFrom`, `reportTo`, `trialDebits`, `trialCredits`, `trialDifference`, `revenue`, `expenses`, `netIncome`, `beginningRetainedEarnings`, `dividends`, `endingRetainedEarnings`, `assets`, `liabilities`, `equity`, `balanceSheetDifference`, `trialBalanced`, `balanceSheetBalanced`. Amount fields are JSON numeric BigDecimals. Don't recompute them in frontend JS.

The financial statement endpoints return JSON data, **not** PDF or email files. Jaymin still owns server-side PDF/email/export orchestration; Jay owns the UI and print controls. A 200 JSON response does not fulfill requirement 85's save/email/print actions.

## API acceptance and security checks

1. The read-only report endpoints are denied without an authenticated Manager session and for Admin/Accountant; the adjustment register is allowed for the three existing roles.
2. Adjustment creation is denied to Admin/unauthenticated users and requires CSRF; it never accepts a creator ID from request JSON.
3. Invalid status, reversed dates and improper pagination are rejected before any DB query; the reports require date parameters.
4. Adjustments are recorded in the **existing** S3 tables with explicit `entry_kind`. Existing standard journal POST still defaults to STANDARD.
5. Submitting a balanced adjusting entry follows the existing S3 validation, pending status and Manager notification outbox.
6. Approval of a pending adjustment uses existing manager authorization and atomic S3 ledger posting, with one posting per line. Rejection has a required reason and does not post.
7. Statement totals depend only on approved `ledger_entries` and the opening account balances, not duplicate legacy ledger postings.
8. Run backend CI and PostgreSQL 17 test suite on PR #67; after merge and Render deploy, perform session-authenticated live API checks without revealing credentials in logs.

## Remaining Jaymin work

- Adjustment-specific detail/status presentation and business handling (e.g. consistently showing the adjustment type in journal detail, stricter distinguishing regular/adjusting workflows if professor expects).
- Complete attachment/notification checks and output formatting in the adjusting-entry context.
- PDF/print/download/email report services with appropriate audit/security protections.
- Any remaining Manager workflow polish, messaging and end-to-end error transitions.
- Coordinate with Phoenix if any database schema change is actually necessary.

## Release precautions

1. The production Supabase SQL migration was manually applied **before** this backend branch is merged. If main is deployed without the new backend endpoints it will keep behaving as Sprint 3.
2. Confirm CI at the **latest PR head**, then review/merge PR #67; deploy Render backend using its existing approved process.
3. Test reports with actual logged-in Manager credentials and adjusting draft with Accountant; never paste passwords into Trello, public logs or GitHub.
4. Do not run the rollback-only smoke test on production.
5. Phoenix owns automated regression evidence and final reconciliation; Ananya records test outcomes and requirement traceability.
