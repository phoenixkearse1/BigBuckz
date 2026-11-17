# Sprint 4 backend handoff — Jaymin to Jay, with Phoenix review notes

Updated November 14, 2026. This document describes the current implementation, not
an implementation plan. Keep this local copy out of commits unless explicitly chosen
for publication. Personal TODOs and failure evidence are separate private notes.

## Code and deployment status

- Repository: https://github.com/phoenixkearse1/BigBuckz
- Backend branch: `feature/sprint4-backend`
- Backend commit: `cc7a85a` — Complete Sprint 4 backend report outputs and adjustment details.
- Foundation: Phoenix PR #67 was merged into main at `cc6986c` before this work.
- The backend feature branch is pushed. These changes have not been merged into main
  by Jaymin; hosted deployment and real inbox delivery have not been verified.
- Frontend integration must run against a backend built from the feature commit or
  a later commit containing it. An older hosted backend may not have these routes.
- No production SQL migration/schema change is included in Jaymin's commit.

Use the existing `API_BASE_URL` export from `frontend/js/api.js`, not a new hard-coded
backend host. Use normal local setup and approved environment values; no credentials
belong in frontend code or this document.

## What the backend now supplies

1. Four SQL-backed JSON financial reports and a financial summary (Phoenix foundation).
2. HTML/PDF download routes for each report, including printable formatting and totals.
3. HTML report email to one optional explicit address, defaulting to the Manager's address.
4. Persisted `entryKind` in journal detail and shared mutation responses.
5. Existing shared adjustment draft/submit/review, attachment, notification and ledger
   APIs retained. There is no second ledger/posting subsystem.

## Financial reports: exact routes and dates

Prefix every route below with `/api/reports/financial/`. All require an authenticated,
active Manager. Admin and Accountant do not receive financial report access.
Dates are ISO calendar strings (`YYYY-MM-DD`), not timestamps; do not convert a date
input through UTC serialization and accidentally shift the user's selected date.

| Report slug | JSON GET | Download GET | Email POST | Required query parameters |
|---|---|---|---|---|
| `trial-balance` | `trial-balance` | `trial-balance/download` | `trial-balance/email` | `asOf` |
| `income-statement` | `income-statement` | `income-statement/download` | `income-statement/email` | `from`, `to` |
| `balance-sheet` | `balance-sheet` | `balance-sheet/download` | `balance-sheet/email` | `asOf` |
| `retained-earnings` | `retained-earnings` | `retained-earnings/download` | `retained-earnings/email` | `from`, `to` |

`GET summary?from=YYYY-MM-DD&to=YYYY-MM-DD` supplies calculated totals and reconciliation flags.

As-of reports show ending positions through that date. Income/retained-earnings reports
use a reporting period. Reject reversed periods in the UI as well as handling the
backend error. There is no independent `from` filter for the as-of statements; a shared
range UI must explain that those reports use its end date as `asOf`.

### JSON response shapes

Report GETs return data, not files. Amounts are JSON numbers backed by BigDecimal.
Render commas and two decimal places, but do not recompute authoritative totals,
retained earnings, running balances or accounting classifications in JavaScript.
Prefer the server-generated outputs for exact saved/emailed financial presentation.

| Response | Exact properties |
|---|---|
| Trial balance array row | `accountId`, `accountNumber`, `accountName`, `category`, `statement`, `debitBalance`, `creditBalance` |
| Income statement array row | `accountId`, `accountNumber`, `accountName`, `category`, `periodAmount` |
| Balance sheet array row | `section`, `accountId`, `accountNumber`, `accountName`, `amount` |
| Retained earnings object | `beginningRetainedEarnings`, `periodRevenue`, `periodExpenses`, `netIncome`, `periodDividends`, `directReChange`, `endingRetainedEarnings` |
| Summary object | `reportFrom`, `reportTo`, `trialDebits`, `trialCredits`, `trialDifference`, `revenue`, `expenses`, `netIncome`, `beginningRetainedEarnings`, `dividends`, `endingRetainedEarnings`, `assets`, `liabilities`, `equity`, `balanceSheetDifference`, `trialBalanced`, `balanceSheetBalanced` |

Balance-sheet synthetic rows can have null account IDs/numbers. Display their labels
and amounts, but do not build account links from null IDs. Preserve server-provided
section/category strings and row values. An empty array is a successful response;
show an informative empty state. Do not invent an empty-state rule from all-zero values:
Phoenix's current trial query can include zero-balance accounts.

### Download and print

Examples:
```text
GET /api/reports/financial/trial-balance/download?asOf=2026-11-14&format=pdf
GET /api/reports/financial/income-statement/download?from=2026-01-01&to=2026-11-14&format=html
```

- Optional `format`: `html` (default) or `pdf`; unsupported values return 400.
- Success: HTTP 200 binary response, `text/html;charset=UTF-8` or `application/pdf`.
- `Content-Disposition` supplies an attachment filename containing report slug/dates.
- Response uses `Cache-Control: no-store`, `nosniff` and a restrictive CSP.
- Read the success response as a Blob, not JSON/text for a PDF.
- Download the Blob through an object URL and revoke the URL after use. For a print
  action, the browser's PDF viewer or opening the saved file provides printing.
  Do not depend on scripts executing inside the HTML report: its CSP is sandboxed.
- Cross-origin frontend code may not be able to read Content-Disposition because it
  is not currently exposed by CORS. Use a deterministic filename from the selected
  report/dates/format rather than requiring access to that header.
- PDFs wrap/paginate rows and repeat headings. The embedded font is not universal;
  unsupported glyphs return a safe 503. Offer HTML as the alternative.

### Report email

Examples:
```text
POST /api/reports/financial/balance-sheet/email?asOf=2026-11-14
POST /api/reports/financial/retained-earnings/email?from=2026-01-01&to=2026-11-14
```
Optional request body, with `Content-Type: application/json`:
```json
{"recipientEmail":"reviewer@example.com"}
```

Omit the body, omit the field, or use null to send to the authenticated Manager's
account email. An explicitly blank address is invalid. One mailbox is supported;
multiple addresses, groups, display-name wrappers, control characters and values over
255 characters are rejected. The UI should clearly identify the selected destination.

Success is HTTP 204 with no response body. Do not call response.json() after a 204.
Email contains formatted HTML in the body, not a PDF attachment. Existing SMTP/Resend
configuration is used. Provider acceptance does not establish inbox delivery. Disable
the send button while a request is in flight; do not automatically retry an ambiguous
failure, since delivery may have occurred before a timeout or log-save failure.

## Sessions, CSRF and client integration

Send `credentials: "include"` on every API request. Role-based UI visibility supplements
server-side authorization. Do not use Supabase privileged credentials in the browser.

For report-email POSTs and journal mutations:
1. Fetch `GET /api/auth/csrf` with session credentials and `cache: "no-store"`.
2. Read its JSON `{ "token": "...", "headerName": "..." }`.
3. Send the returned header name and token on the mutation, with the same session.
4. Refresh the token normally after session changes; do not automatically replay a send.

The general `request()` helper in `frontend/js/api.js` currently attaches CSRF only
for account paths and reads non-JSON as text. Calling it unchanged for report-email
POSTs or PDF downloads is insufficient. The private `journalRequest()` inside
`frontend/js/journal-api.js` already demonstrates token bootstrapping, Blob responses
and 204 handling. Extend a shared helper deliberately; it is not currently exported.

Standalone example for the new report-email call:
```js
import { API_BASE_URL } from "./api.js";

async function requireSuccess(response) {
  if (response.ok) return response;
  const body = await response.json().catch(() => ({}));
  const error = new Error(body.error || "The request could not be completed.");
  error.code = body.code;
  error.status = response.status;
  throw error;
}

async function emailReport(report, dates, recipientEmail) {
  const query = new URLSearchParams(dates);
  const tokenResponse = await requireSuccess(await fetch(`${API_BASE_URL}/api/auth/csrf`, {
    credentials: "include", cache: "no-store"
  }));
  const csrf = await tokenResponse.json();
  if (!csrf.headerName || !csrf.token) throw new Error("Refresh your session and try again.");
  const response = await requireSuccess(await fetch(
    `${API_BASE_URL}/api/reports/financial/${report}/email?${query}`, {
      method: "POST", credentials: "include",
      headers: { "Content-Type": "application/json", [csrf.headerName]: csrf.token },
      body: JSON.stringify(recipientEmail == null ? {} : { recipientEmail })
    }
  ));
  return response.status; // 204; no JSON response body
}
```

Use only the four documented report slugs and appropriate date keys. The example is
integration guidance, not an already-added frontend feature.

## Adjusting entries and existing journal workflow

| Method and endpoint | Role / behavior |
|---|---|
| `POST /api/journals/adjustments` | Manager/Accountant; creates ADJUSTING DRAFT; HTTP 201 |
| `GET /api/journals/adjustments` | Admin/Manager/Accountant; adjustment-only array |
| `GET /api/journals/{id}` | Existing role-authorized detail |
| `PUT /api/journals/{id}` | Existing owner draft header edit |
| `POST /api/journals/{id}/lines` | Add line through existing owner/state validation |
| `PUT /api/journals/{id}/lines/{lineId}` | Correct an editable line |
| `DELETE /api/journals/{id}/lines/{lineId}` | Remove an editable line |
| `PUT /api/journals/{id}/reset` | Owner DRAFT reset; clears lines, retains header |
| `DELETE /api/journals/{id}` | Owner DRAFT only; dependencies can prevent deletion |
| `PUT /api/journals/{id}/submit` | Existing validation; DRAFT/corrected REJECTED to PENDING |
| `PUT /api/journals/{id}/approve` | Manager; PENDING only; no self-approval; atomic DB posting |
| `PUT /api/journals/{id}/reject` | Manager; PENDING only; nonblank rejection comment required |

Create header body:
```json
{"entryDate":"2026-11-14","description":"Accrued expense adjustment"}
```
Add-line body (repeat with appropriate accounts and opposite side):
```json
{"lineNumber":1,"accountId":123,"side":"DEBIT","amount":100.00,"description":"Accrued expense"}
```
Rejection body:
```json
{"rejectionComment":"Correct the account allocation."}
```
IDs above are illustrative; use actual chart-of-accounts IDs, not these sample values.
Creator identity is derived from the session. Do not send a creator ID or editable kind.

Adjustment-list filters: `status`, `from`, `to`, `accountName`, `amount`, `limit`, `offset`.
Statuses are DRAFT/PENDING/APPROVED/REJECTED; limit defaults to 100 and must be 1–500.
Offset must be nonnegative and bounded; amount must be positive with at most two
fractional digits. Lists return arrays, not a new page-wrapper object. The generic
journal list can contain standard and adjusting entries: use `/adjustments` for the
adjustment register. Existing `getJournals`/`createJournal` helpers still call regular
routes; add adjustment-specific helper methods rather than changing regular behavior.

### New detail field

Every successful shared journal-detail/mutation response now includes a root-level
`entryKind`, not `journal.entryKind`. Shape below is abbreviated:
```json
{
  "journal": {"id":42,"entryDate":"2026-11-14","status":"DRAFT"},
  "lines": [],
  "entryKind":"ADJUSTING"
}
```
Existing journal fields are `id`, `entryDate`, `description`, `status`, `createdByUserId`,
`reviewedByUserId`, `rejectionComment`, `submittedAt`, `reviewedAt`, `postedAt`, `lineCount`,
`totalDebits`, `totalCredits`, `balanced`. Existing lines are unchanged. Standard entries
return `entryKind: "STANDARD"`. List rows do not gain this field. Use detail.entryKind
for labels, including when navigating through ledger post references.

Reuse existing attachment APIs: GET/POST `/api/journals/{id}/attachments`, and GET
`/api/journals/{id}/attachments/{attachmentId}/download`. Upload uses multipart field
`file`; do not manually set the multipart Content-Type boundary. Allowed files:
PDF, DOC/DOCX, XLS/XLSX, CSV, JPG/JPEG and PNG, with a 10 MiB limit and content validation.
Pending/approved entries are locked for editing/upload; rejected entries permit
supported correction/resubmission. Reset/delete remain DRAFT-only. A draft with
attachments/notification/posting dependencies can return a deletion conflict.

At least one debit and credit are required and totals must balance. Invalid submissions
remain errors; pending/rejected adjustments do not affect posted reports. Successful
approval posts through the existing DB mechanism. Refresh affected journal, ledger
and report views after successful mutations. UI code must not post ledger rows itself.
Manager notifications use the existing outbox/worker; submission does not guarantee
that an email has already arrived by the time the HTTP response returns.

## Errors and UI expectations

Errors normally return catalog-backed JSON:
```json
{"code":"EMAIL_RECIPIENT","error":"A database-backed user-facing message."}
```
The message above is illustrative. Display the actual `error` text; do not hard-code
catalog wording or show database/provider exceptions. Do not insert it as raw HTML.

| Status | Typical meaning / action |
|---|---|
| 400 | Invalid/missing dates, reversed range, unsupported format/report, invalid recipient or journal input; correct inputs |
| 403 | Missing/expired session, forbidden role/ownership, self-approval or invalid/missing CSRF; prompt appropriate session/permission action |
| 404 | Missing journal/line/account/attachment; handle stale navigation |
| 409 | Invalid journal state, duplicate account or deletion dependencies; refresh/resolve |
| 413 | Oversized source document |
| 503 | Database/storage/output/delivery unavailable; report email failure is not permission for automatic resend |

Useful codes: `INVALID_REQUEST`, `INVALID_FILTER`, `S4R001`, `EMAIL_RECIPIENT`,
`EMAIL_UNAVAILABLE`, `CSRF_INVALID`, `AUTHENTICATION_REQUIRED`, `FORBIDDEN`,
`NOT_FOUND`, `CONFLICT`, `UNAVAILABLE`. Existing JRN codes remain authoritative.
Render validation messages in red and remove stale errors when their cause is corrected
or the next operation succeeds. Preserve the current form for correction after failures.

Jay's integration tasks: report choices/date inputs; data/summary rendering; save/PDF/
print/email buttons and loading/error states; adjustment register/create/review screens;
entryKind labels; account-to-ledger and PR-to-journal links; status filters and refresh.
Retain existing account-event, account-email and ledger workflows, including current
server-returned running balances. Hide/disable unavailable actions without relying on
UI restrictions as security.

## Phoenix: changes to review

- `JournalRepository.findEntryKind(id)` adds one parameterized header read per detail.
  It preserves the S3 total views and generic list projections; no schema migration.
- `JournalDetailResponse` adds root entryKind and retains the old two-argument Java
  constructor for source compatibility. Real service responses supply persisted kind.
- `JournalService` detail builder returns 404 if kind/header disappears and safe 503 for
  unexpected stored kind; does not guess STANDARD or alter stored classification.
- `Sprint4FinancialReportService` adds formatting composition that reads rows/totals
  within its existing read-only repeatable-read transaction. No accounting SQL duplicated.
- Existing S3 PostgreSQL fixtures add the minimum S4 header column for detail reads;
  JournalServiceTest stubs/assertions now cover STANDARD/ADJUSTING creation responses.
- New email authorization/CSRF matcher and controller advice inclusion; shared EmailService
  gains HTML delivery, serializer-based JSON escaping and preserved interrupt status.
- PDFBox 3.0.8 dependency and OFL-licensed embedded Noto Sans font added.

Existing findings for Phoenix, not fixed or introduced in this branch: literal
backslash-n sequences at Sprint2 chart-of-accounts SQL line 280; obsolete exact error
catalog count assertion; a journal test fixture repeats an account now rejected by
JRN011. Full opt-in suite is not green. Also confirm intended trial zero-balance policy:
the work-division discussion and current SQL fixture expectation differ. No filtering
or accounting policy was silently introduced in Java to resolve that discrepancy.

## Verification and limits

- Clean standard backend suite under Java 21: 415 passed, 55 skipped, no failures/errors.
- Full-security Java21 checks covered all four email routes, roles, CSRF, recipients
  (including group/control-character rejection), safe failures and mocked SMTP/Resend.
- Isolated PostgreSQL report repository -> transactional service -> four HTML/PDF outputs
  passed; S4 migration twice/assertions/release checks passed with reconciled fixture totals.
- PDF parsing, pagination, repeated headers, large exact amounts and supported Unicode
  checked; detail lookup/JSON compatibility checked. This is local evidence, not hosted CI.
- Full opt-in DB suite previously yielded 440 passing cases, 1 failure and 52 errors
  from the recorded legacy issues. No claim of all adjustment E2E paths passing.
- Real inbox delivery, live uploads, hosted deployment and completed frontend acceptance
  have not been demonstrated by this handoff. Phoenix owns full automated/integrity
  coverage; Jay owns frontend integration; Ananya owns formal release/test documentation.
- No credentials or private test logs are included in this shareable document.
