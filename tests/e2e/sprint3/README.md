# Sprint 3 Full Browser Acceptance and Demo Evidence

This is a Playwright **real-browser** regression suite. It is distinct from the existing `tests/frontend/sprint3-journal-api.test.mjs` mock-HTTP contract tests. These tests sign in as three real users and exercise deployed Sprint 3 pages and backend APIs. GitHub Actions produces **full-page numbered screenshots, per-test video recordings, Playwright traces, HTML/JUnit/JSON reports, and a continuous cross-role demo recording**.

## Safety: staging only

**DO NOT run against production frontend, backend, or production Supabase.** The workflow refuses known production Render hosts, requires staging/test-style domains, and requires an explicit `BIGBUCKZ_SPRINT3_DATABASE_ISOLATED=YES` confirmation. These checks are safeguards, **not proof of database isolation**. Before enabling, confirm the staging backend database connection points to a disposable **separate PostgreSQL instance/project**, the object storage bucket is staging-only, and outgoing email is directed to a test mail sink. Journal approvals create immutable ledger postings, and other tests leave journal drafts and attachments behind. Reset the isolated DB between full reruns as needed.

Deploy the frontend **from this PR** to a dedicated staging frontend URL (its `frontend/js/api.js` must support the staging API override) and deploy the Sprint 3 backend to a dedicated staging API service. Apply `database/sprint3_journalizing_ledger.sql` and `database/sprint3_error_messages.sql` on the staging PostgreSQL project and seed active Chart of Accounts including at least two different active accounts. Configure CORS and cookie handling so the staging frontend can authenticate to the staging API.

In GitHub repository **Settings → Secrets and variables → Actions**, configure these **repository variables**:
- `BIGBUCKZ_SPRINT3_STAGING_URL`: HTTPS frontend domain containing `staging`, `stage`, `preview`, `test`, or `dev` in hostname
- `BIGBUCKZ_SPRINT3_STAGING_API_URL`: HTTPS backend domain containing a staging/test marker (must be a separate backend)
- `BIGBUCKZ_SPRINT3_DATABASE_ISOLATED`: `YES` **only after explicitly verifying isolated storage and database**
- `BIGBUCKZ_SPRINT3_MAIL_SANDBOX`: `YES` only if staging SMTP is pointed to a real testing mail sink and recipient accounts are test addresses (enables an actual email send test; otherwise that **one** test is intentionally skipped)

Configure **Actions secrets** for **staging** login accounts:
- `BIGBUCKZ_E2E_ADMIN_USERNAME` and `BIGBUCKZ_E2E_ADMIN_PASSWORD`
- `BIGBUCKZ_E2E_MANAGER_USERNAME` and `BIGBUCKZ_E2E_MANAGER_PASSWORD`
- `BIGBUCKZ_E2E_ACCOUNTANT_USERNAME` and `BIGBUCKZ_E2E_ACCOUNTANT_PASSWORD`

> Note: if these secrets currently belong to **production** accounts, replace them with staging-only users before running Sprint 3 tests. A separate set of Sprint 3-specific role secrets is preferable if you also need to preserve the Sprint 2 workflow.

## Run the workflow

1. First open the PR and confirm the **test-catalog** check passes. It syntax-checks the sources and verifies that at least 100 Playwright cases are registered, **without logging in or modifying data**.
2. Merge after review and stage deployment, or manually dispatch the workflow from a staging-ready branch.
3. Go to **Actions → Sprint 3 Full Browser Acceptance + Demo → Run workflow**, enter `YES` for `confirm_staging`, and start.
4. After completion, open the **sprint3-full-browser-demo** artifact under the workflow run. Inspect `html-report/index.html`, `results.xml`, `results.json`, `evidence/TC-S3-...` and the test-results video/trace folders.
5. Find **TC-S3-FLOW-006** for the **continuous full demo video**. It signs in as Accountant, Administrator, Manager, and back, creates a balanced journal, rejects, resubmits, approves, and verifies ledger posting. The numbered full-page screenshots document each action.
6. Only claim a case **passed** if GitHub Actions shows an executed pass. Retain failed evidence and rerun after fixes; do not treat registered tests as tested functionality.

## Coverage

- Every role: authenticated dashboard, journal status tabs, filters, create permission, journal editor fields and state, debit/credit controls, decimal-safe calculator, account ledger metadata/filtering, account detail links, and email-composer authorization.
- Accountant: real journal draft, line add/edit, negative amount validation, unbalanced transaction prevention, source-file upload, rejection/resubmission and manager approval evidence.
- Manager: own-journal creation, pending review, self-approval prohibition, rejection reason and approval, plus backend email authorization checks.
- Administrator: read access to approved journals/ledgers; inability to create/approve journal entries; authorized account email composer, and backend authorization check.
- Server tests: denied ADMIN create, denied ACCOUNTANT approve, denied MANAGER email recipient lookup, sanitized missing-journal errors.
- Email delivery: an **optional explicitly guarded** real send to staging-only mail sandbox. If not configured, the result is transparently marked **skipped**, not passed.

## Evidence and known limitations

Screenshots are numbered per test case and attached to the HTML test report. Playwright records the **entire Chromium page session** of every case (`video: on`) plus traces, including failures. The full-demo test remains one page/context while switching roles so its video is continuous. Credentials are entered in the login page but the full-demo/acceptance videos include that browser interaction; **treat the artifacts as sensitive**, restrict Actions artifact access, and avoid using real personal accounts. Screenshots are captured **only after login**, so they do not expose typed passwords.

The workflow does not prove automatic cleanup, SMTP inbox delivery (unless mail sink verification is added), PDF report correctness, all concurrency behavior, or production correctness. It also does not exercise 100 independent approval mutations: most of the role-by-role cases are read-only browser UI assertions, with separate real staging lifecycle tests. Existing Java repository/service/security tests and mock transport tests remain valuable in combination.

If staging isn't deployed/configured, this PR provides an executable suite and a validated catalog, but it cannot claim executed end-to-end passes.
