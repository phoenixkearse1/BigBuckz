# Sprint 2 Playwright screenshot evidence (read-only starter suite)

This suite opens the **real** BigBuckz frontend in Chromium, authenticates with a dedicated test ADMIN, then captures numbered full-page screenshots for each case. It uses no mocked responses and it does **not** create, edit, or deactivate accounts. Intended to avoid modifying the 43 course accounts.

## Setup

1. In GitHub **Settings > Secrets and variables > Actions**, add repository secrets:
   - `BIGBUCKZ_E2E_ADMIN_USERNAME`
   - `BIGBUCKZ_E2E_ADMIN_PASSWORD`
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
