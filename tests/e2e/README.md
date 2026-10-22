# Sprint 2 Playwright screenshot evidence (read-only starter suite)

This suite opens the **real** BigBuckz frontend in Chromium, authenticates with a dedicated test ADMIN, then captures numbered full-page screenshots for each case. It uses no mocked responses and it does **not** create, edit, or deactivate accounts. Intended to avoid modifying the 43 course accounts.

## Setup

1. In GitHub **Settings > Secrets and variables > Actions**, add repository secrets:
   - `BIGBUCKZ_E2E_ADMIN_USERNAME`
   - `BIGBUCKZ_E2E_ADMIN_PASSWORD`
   - `BIGBUCKZ_E2E_MANAGER_USERNAME`
   - `BIGBUCKZ_E2E_MANAGER_PASSWORD`
   - `BIGBUCKZ_E2E_ACCOUNTANT_USERNAME`
   - `BIGBUCKZ_E2E_ACCOUNTANT_PASSWORD`
2. Open **Actions > Sprint 2 Browser Evidence > Run workflow**.
3. When finished, download the `sprint2-browser-evidence` artifact from the workflow run.

Alternatively from `tests/e2e` run `npm install`, `npx playwright install chromium`, and `npm test` with the two environment variables set. You may set `BIGBUCKZ_E2E_URL` to an explicitly controlled deployment URL.

## Evidence produced

- `artifacts/evidence/TC-.../01_...png` etc: screenshot flow per test
- `artifacts/html-report`: Playwright interactive HTML report
- `artifacts/results.xml`: machine-readable JUnit results
- `artifacts/test-results`: traces/videos on failed cases

**Security:** screenshots of signed-in pages can contain personal data. Inspect and redact as necessary before submitting. Do not share the ZIP publicly. Do not put secrets in code.

## Scope and limitations

Initial coverage: five **read-only** Chart of Accounts acceptance flows (list and number format, search/clear, four-digit client validation, category guidance, ledger link). These do not claim complete Sprint 2 requirement coverage, or validate journal entries/solved-problem transactions. They are intended as a working screenshot-evidence foundation; remaining requirement-specific cases must be added using an isolated/staging test database seeded with disposable accounts.

If tests are skipped, missing credentials or inaccessible login must be resolved; skipped tests are **not** passing evidence. Actual results only come from completed browser runs, not generated examples. Never run mutating E2E tests against shared production data.

## Role coverage

The suite also captures separate login, account listing, search, filter reset, and account maintenance access evidence for Administrator, Manager, and Accountant. Manager/Accountant role tests confirm create/edit links are absent and directly visiting the account creation page disables the form. Missing role credentials produce a failed test, not a successful run. These are browser UI tests; backend permission enforcement is tested separately in Maven, and a real API authorization probe should be added against an isolated environment before claiming end-to-end write-security coverage.
