# BigBuckz Sprint 4 — 181-case acceptance matrix + Playwright screenshot evidence

## Source of truth
- SWE4713 Sprint 4 — Adjusting Entries and Financial Reports feature list, items 1–35
- Accounting Software — Sprint List, requirements 85–119
- Accounting relationships additionally validated through independent numeric reconciliation assertions

The separately supplied Excel matrix has 181 unique scenarios: **111 read-only** and **70 write-gated**. It captures Case ID, exact source requirement, role, steps, expected financial result, evidence filename, fixture, status and owner. This folder supplies an additional runnable read-only browser catalog, with its own `TC-S4-RD-###` IDs; these are individual automated assertions, **not** evidence that all 181 matrix scenarios have been executed.

## What is automated now
- 100+ independent real Playwright browser assertions: Administrator, Manager and Accountant navigation; account links; ledger fields, PR positions and filters; adjusting-entry register; event-log filters; Manager report access; financial statement controls and arithmetic; unauthorized report access.
- Each assertion signs in, executes, asserts, then saves `artifacts/sprint4/evidence/TC-S4-RD-###/01_assertion_passed.png` and an assertion JSON record.
- JUnit/XML, JSON and HTML reports are archived separately. Failed tests do **not** get a success screenshot; Playwright failure screenshot is saved in test-results.
- **No financial mutations are performed by this suite**. It does not upload documents, send emails, create journals or approve adjustments.
- The numeric UI assertions independently compute trial balance equality, net income, retained earnings bridge and balance sheet equality from displayed numbers, but that does not independently verify the SQL ledger beneath them. Database/reconciliation cases in Excel still need separate controlled evidence.

## CI
PR CI runs only `--list` and validates that the browser test catalog has at least 100 tests. It does not authenticate or modify data.

To capture actual screenshot evidence, merge reviewed code, set GitHub Actions variables:
- `BIGBUCKZ_SPRINT4_FRONTEND_URL` — full frontend origin (without `/pages`)
- `BIGBUCKZ_SPRINT4_API_URL` — full backend origin (without `/api`)

Configure six GitHub Actions **secrets**:
- `BIGBUCKZ_SPRINT4_ADMIN_USERNAME` / `BIGBUCKZ_SPRINT4_ADMIN_PASSWORD`
- `BIGBUCKZ_SPRINT4_MANAGER_USERNAME` / `BIGBUCKZ_SPRINT4_MANAGER_PASSWORD`
- `BIGBUCKZ_SPRINT4_ACCOUNTANT_USERNAME` / `BIGBUCKZ_SPRINT4_ACCOUNTANT_PASSWORD`

Then GitHub **Actions → Sprint 4 Browser Evidence (Read Only) → Run workflow** with `confirm_readonly=YES`. The job uses one worker, no retries, no trace and no video, so passwords aren't recorded. It does not assert that current browser tests all pass: actual results depend on the deployed app, credentials, seed data and server availability.

## Gated accounting-write suite (matrix only)
The Excel matrix contains cases involving creating adjusting journals, attaching documents, submitting, rejecting, approving, testing double posting, email receipt and SQL invariants. These need test transactions with uniquely labeled IDs, independent pre/post accounting queries, and a proper reversal procedure. **They are not yet executable in the read-only workflow.** Do not run them against live Supabase without consciously authorizing mutations. A database rollback cannot undo an already committed approved journal.

## Evidence acceptance
- Screenshots must show actual assertion state, not just an opened screen.
- For money assertions, attach numerical before/after JSON and a DB or API reconciliation query where appropriate.
- Never mark tests Pass in the spreadsheet because they are registered; mark Pass only after the run artifacts show actual success.
- Redact demo emails/passwords and use GitHub Secrets, never inline credentials.
