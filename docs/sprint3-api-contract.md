# Sprint 3 Backend API Contract

**Owner:** Jaymin  
**Frontend recipient:** Jay Jalla  
**Branch:** `feature/sprint3-backend`  
**Backend implementation commit:** `dc00474`  
**Status:** Ready for frontend integration; live-service verification pending  
**Stack:** Java, Spring Boot, PostgreSQL, Supabase Storage

This contract documents the implemented journal, review, ledger, attachment, and account-email APIs. Local backend and HTTP workflow testing have passed. Frontend integration and real storage/email delivery remain unverified.

## 1. Connection and Authentication

All paths below are relative to the backend URL.

- Local default: `http://localhost:8080`
- Hosted URL: use the deployment containing this branch. The existing main deployment may not contain these APIs.

Authentication uses the existing session cookie, not a bearer token.

```http
POST /api/auth/login
Content-Type: application/json
```

```json
{
  "username": "your-username",
  "password": "your-password"
}
```

Never hardcode credentials in frontend code or this document.

### CSRF

All Sprint 3 mutation requests require a CSRF token.

1. Log in and preserve the session cookie.
2. Request `GET /api/auth/csrf` using the same cookie.
3. Send the returned token under the returned header name on POST, PUT, and DELETE requests.
4. Fetch a fresh token after login because login clears the previous token.

Example response:

```json
{
  "headerName": "X-CSRF-TOKEN",
  "token": "<token>"
}
```

Browser requests must include credentials:

```javascript
const response = await fetch(`${API_BASE}/api/auth/csrf`, {
  credentials: "include"
});
const csrf = await response.json();

const result = await fetch(`${API_BASE}/api/journals`, {
  method: "POST",
  credentials: "include",
  headers: {
    "Content-Type": "application/json",
    [csrf.headerName]: csrf.token
  },
  body: JSON.stringify({
    entryDate: "2026-11-01",
    description: "Office supplies purchase"
  })
});

const data = await result.json();

if (!result.ok) {
  // Display data.error as plain text.
}
```

The frontend origin must be allowed by backend CORS configuration. Cross-origin cookie settings must match the deployment.

The backend resolves the acting user from the authenticated session. Do not send creator, reviewer, or uploader IDs to identify the acting user.

## 2. Permissions

| Action | ADMIN | MANAGER | ACCOUNTANT |
| --- | --- | --- | --- |
| Read journals, lines, attachments, and ledgers | Yes | Yes | Yes |
| Create a journal | No | Yes | Yes |
| Change lines or submit a journal | No | Own journals only | Own journals only |
| Update header or reset draft lines | No | Own DRAFT journals only | Own DRAFT journals only |
| Upload source document | No | Own DRAFT/REJECTED journals only | Own DRAFT/REJECTED journals only |
| Approve/reject | No | Active manager; PENDING only | No |
| Initiate account-page email | Yes | No | Yes |

Managers cannot approve journals they created. Self-rejection is not separately prohibited.

Sessions are revalidated against current user/account permissions.

## 3. Endpoint Summary

All journal mutation endpoints return a journal detail object.

| Method | Path | Request | Success |
| --- | --- | --- | --- |
| GET | `/api/journals` | Optional filters/pagination | 200 summary array |
| GET | `/api/journals/{id}` | None | 200 detail |
| POST | `/api/journals` | Header JSON | 201 detail |
| PUT | `/api/journals/{id}` | Header JSON; date required | 200 detail |
| POST | `/api/journals/{id}/lines` | Line JSON | 201 detail |
| PUT | `/api/journals/{id}/lines/{lineId}` | Line JSON | 200 detail |
| DELETE | `/api/journals/{id}/lines/{lineId}` | None | 200 detail |
| PUT | `/api/journals/{id}/reset` | None | 200 detail |
| PUT | `/api/journals/{id}/submit` | None | 200 detail |
| PUT | `/api/journals/{id}/approve` | None | 200 detail |
| PUT | `/api/journals/{id}/reject` | Rejection JSON | 200 detail |
| GET | `/api/accounts/{id}/ledger` | Optional filters/pagination | 200 ledger object |
| GET | `/api/journals/{journalId}/attachments` | None | 200 metadata array |
| POST | `/api/journals/{journalId}/attachments` | Multipart field `file` | 201 metadata |
| GET | `/api/journals/{journalId}/attachments/{attachmentId}/download` | None | 200 binary |
| GET | `/api/accounts/{accountId}/email-recipients` | None | 200 recipient array |
| POST | `/api/accounts/{accountId}/email` | Email JSON | 200 message |

There is no dedicated `/api/journals/pending` route. Use:

```http
GET /api/journals?status=PENDING
```

There is no journal-header DELETE endpoint, attachment delete/replace endpoint, or notification-processing HTTP endpoint.

## 4. Journal Requests

### Create or Update Header

```json
{
  "entryDate": "2026-11-01",
  "description": "Office supplies purchase"
}
```

| Field | Type | Rules |
| --- | --- | --- |
| `entryDate` | Date string | `YYYY-MM-DD`; optional on create, required on update |
| `description` | String | Required, nonblank, maximum 2,000 characters |

Header updates are allowed only for the author's DRAFT journals.

### Add or Update Line

```json
{
  "lineNumber": 1,
  "accountId": 123,
  "side": "DEBIT",
  "amount": 125.50,
  "description": "Supplies"
}
```

| Field | Type | Rules |
| --- | --- | --- |
| `lineNumber` | Integer | Positive; unique within the journal |
| `accountId` | Integer ID | Required; must reference an active account |
| `side` | String | `DEBIT` or `CREDIT`; case insensitive |
| `amount` | Decimal number | Positive; maximum two decimal places; fits NUMERIC(18,2) |
| `description` | String or null | Optional; maximum 2,000 characters |

Multiple debit and credit lines are supported. Adding/updating/deleting lines is allowed for the author's DRAFT or REJECTED journals.

Use decimal-safe handling for monetary values. Backend calculations use `BigDecimal`; do not rely on JavaScript floating-point totals as the authoritative validation result.

## 5. Journal Responses

### Journal Summary

| Field | Type |
| --- | --- |
| `id` | Integer ID |
| `entryDate` | Date string |
| `description` | String |
| `status` | `DRAFT`, `PENDING`, `APPROVED`, or `REJECTED` |
| `createdByUserId` | Integer ID |
| `reviewedByUserId` | Integer ID or null |
| `rejectionComment` | String or null |
| `submittedAt` | Timestamp or null |
| `reviewedAt` | Timestamp or null |
| `postedAt` | Timestamp or null |
| `lineCount` | Integer |
| `totalDebits` | Decimal number |
| `totalCredits` | Decimal number |
| `balanced` | Boolean |

### Journal Detail

```json
{
  "journal": {
    "id": 42,
    "entryDate": "2026-11-01",
    "description": "Office supplies purchase",
    "status": "DRAFT",
    "createdByUserId": 7,
    "reviewedByUserId": null,
    "rejectionComment": null,
    "submittedAt": null,
    "reviewedAt": null,
    "postedAt": null,
    "lineCount": 2,
    "totalDebits": 125.50,
    "totalCredits": 125.50,
    "balanced": true
  },
  "lines": [
    {
      "id": 101,
      "journalEntryId": 42,
      "lineNumber": 1,
      "accountId": 123,
      "side": "DEBIT",
      "amount": 125.50,
      "description": "Supplies"
    },
    {
      "id": 102,
      "journalEntryId": 42,
      "lineNumber": 2,
      "accountId": 124,
      "side": "CREDIT",
      "amount": 125.50,
      "description": "Cash payment"
    }
  ]
}
```

IDs and dates in examples are illustrative; use IDs returned by the actual environment.

Lines are returned with DEBIT before CREDIT, then by line number and line ID.

### Journal List

`GET /api/journals` returns a JSON array of journal summaries, not a wrapper:

```json
[
  {
    "id": 42,
    "entryDate": "2026-11-01",
    "description": "Office supplies purchase",
    "status": "PENDING",
    "createdByUserId": 7,
    "reviewedByUserId": null,
    "rejectionComment": null,
    "submittedAt": "2026-11-01T12:00:00Z",
    "reviewedAt": null,
    "postedAt": null,
    "lineCount": 2,
    "totalDebits": 125.50,
    "totalCredits": 125.50,
    "balanced": true
  }
]
```

An empty result is `[]`.

## 6. Journal Search and Pagination

| Parameter | Type | Behavior |
| --- | --- | --- |
| `status` | String | Optional; DRAFT/PENDING/APPROVED/REJECTED, case insensitive |
| `from` | Date | Inclusive lower entry-date bound |
| `to` | Date | Inclusive upper entry-date bound |
| `accountName` | String | Case-insensitive literal substring of a line's account name |
| `amount` | Decimal | Exact individual line amount; positive, maximum two decimal places |
| `limit` | Integer | Default 100; range 1–500 |
| `offset` | Integer | Default 0; range 0–2147483147 |

Filters combine with AND. `from` must not exceed `to`.

Example:

```http
GET /api/journals?status=PENDING&from=2026-11-01&to=2026-11-30&accountName=cash&amount=125.50&limit=100&offset=0
```

Use equal `from` and `to` values for a single date.

Results sort by entry date descending, then journal ID descending.

Journal lists do not include `totalCount`, `hasMore`, or `nextOffset`. Advance offset by the number of returned records. Stop when fewer than `limit` records are returned; an exactly full final page may require one additional request.

Offset pagination is not a snapshot across requests. Refresh after creation, submission, or review.

## 7. Journal Lifecycle and Manager Review

Supported transitions:

```text
DRAFT → PENDING → APPROVED
                ↘ REJECTED → correction → PENDING
```

### Submit

```http
PUT /api/journals/42/submit
```

No request body.

Submission requires:

- Authenticated author.
- DRAFT or REJECTED status.
- At least one debit and one credit.
- Exactly equal debit and credit totals.
- Valid line/account data.

The backend and database perform validation transactionally.

### Approve

```http
PUT /api/journals/42/approve
```

No request body.

Approval requires an active MANAGER, PENDING status, and a reviewer different from the author.

Approval posts through the database trigger within the transaction. Java does not insert ledger rows directly. Duplicate/concurrent approval must not create duplicate postings.

### Reject

```http
PUT /api/journals/42/reject
Content-Type: application/json
```

```json
{
  "rejectionComment": "Please correct the account and amounts."
}
```

The comment is required, trimmed, and limited to 2,000 characters.

Rejected journals do not affect ledger balances. Their lines may be corrected by the author and resubmitted.

### Reset and Cancel

```http
PUT /api/journals/42/reset
```

Reset is author-only and DRAFT-only. It removes lines while retaining the header, date, description, attachments, and audit history.

There is no persisted CANCELLED status or cancel endpoint. The UI may navigate away while leaving the draft saved.

APPROVED journals and ledger postings are immutable.

## 8. Account Ledger

```http
GET /api/accounts/123/ledger
```

ADMIN, MANAGER, and ACCOUNTANT may read ledgers.

### Parameters

| Parameter | Behavior |
| --- | --- |
| `from`, `to` | Inclusive transaction-date bounds |
| `accountName` | Case-insensitive literal substring of this account's name |
| `amount` | Exact debit or credit amount; positive, maximum two decimal places |
| `limit` | Default 100; range 1–1000 |
| `offset` | Default 0; range 0–2147482646 |

Filters combine with AND.

### Response

```json
{
  "account": {
    "id": 123,
    "accountNumber": 100,
    "accountName": "Cash",
    "normalSide": "DEBIT",
    "initialBalance": 1000.00
  },
  "entries": [
    {
      "posting": {
        "ledgerEntryId": 1,
        "accountId": 123,
        "accountNumber": 100,
        "accountName": "Cash",
        "postReference": 42,
        "journalEntryLineId": 101,
        "transactionDate": "2026-11-01",
        "description": "Example debit posting",
        "debit": 125.50,
        "credit": 0,
        "postedAt": "2026-11-01T12:00:00Z",
        "postedRunningBalance": 125.50
      },
      "balance": 1125.50
    }
  ],
  "limit": 100,
  "offset": 0,
  "hasMore": false,
  "nextOffset": null
}
```

Important behavior:

- `balance = initialBalance + postedRunningBalance`.
- The database accounts for debit-normal versus credit-normal movement.
- Filters and pagination do not reset running balances.
- Rows sort by transaction date, post reference, then ledger entry ID.
- `postReference` is the originating journal ID. Navigate using `GET /api/journals/{postReference}`.
- For another page, use `nextOffset` with identical filters.
- Empty ledgers return account metadata and `entries: []`.
- Inactive accounts remain readable for history.
- Missing accounts return 404 with code `JRN009`.
- Separate page requests do not share a database snapshot; refresh after posting.

## 9. Source Documents

### Upload

```http
POST /api/journals/42/attachments
Content-Type: multipart/form-data
```

Multipart field: `file`.

Do not send JSON or set the multipart Content-Type manually when using browser FormData:

```javascript
const form = new FormData();
form.append("file", selectedFile);

const response = await fetch(
  `${API_BASE}/api/journals/${journalId}/attachments`,
  {
    method: "POST",
    credentials: "include",
    headers: {
      [csrf.headerName]: csrf.token
    },
    body: form
  }
);
```

Uploads require the author and DRAFT or REJECTED status.

### Supported Files

- PDF: `.pdf`
- Word: `.doc`, `.docx`
- Excel: `.xls`, `.xlsx`
- CSV: `.csv`, UTF-8 text
- Images: `.jpg`, `.jpeg`, `.png`

Maximum file size: **10 MiB**. Multipart request maximum: **11 MiB**, including overhead.

The backend validates extension, MIME, bounded content signatures, and filename rules. These checks are not full document parsing or malware scanning.

### Metadata Response

```json
{
  "id": 11,
  "journalEntryId": 42,
  "originalFilename": "receipt.pdf",
  "mimeType": "application/pdf",
  "fileSizeBytes": 1024,
  "uploadedByUserId": 7,
  "uploadedAt": "2026-11-01T12:00:00Z"
}
```

### List

```http
GET /api/journals/42/attachments
```

Returns an array of metadata objects, or `[]`.

### Download

```http
GET /api/journals/42/attachments/11/download
```

Returns binary content, not JSON. Preserve the authenticated session.

Response headers include:

- Stored MIME type.
- Attachment Content-Disposition.
- `Cache-Control: no-store`.
- `X-Content-Type-Options: nosniff`.

Attachment lookup is scoped to both journal ID and attachment ID.

Files are stored privately. The API does not expose service keys, object paths, or unrestricted public URLs.

There is no attachment delete/replace endpoint.

## 10. Account-Page Email

These actions reuse the existing backend EmailService.

### Recipient Permissions

- ADMIN may email active MANAGER or ACCOUNTANT users.
- ACCOUNTANT may email active MANAGER or ADMIN users.
- MANAGER cannot initiate email through these routes.

### Recipient Lookup

```http
GET /api/accounts/123/email-recipients
```

```json
[
  {
    "userId": 8,
    "firstName": "Example",
    "lastName": "Manager",
    "role": "MANAGER"
  }
]
```

The response omits email addresses. Only allowed active recipients with valid addresses are returned.

### Send

```http
POST /api/accounts/123/email
Content-Type: application/json
```

```json
{
  "recipientUserId": 8,
  "subject": "Account question",
  "message": "Please review this account."
}
```

| Field | Rules |
| --- | --- |
| `recipientUserId` | Required positive stored-user ID |
| `subject` | Required, nonblank, maximum 200 characters; no control characters |
| `message` | Required, nonblank, maximum 10,000 characters; ordinary line breaks and tabs allowed |

The backend resolves the recipient address from stored user data. Arbitrary recipient addresses and sender IDs are not accepted.

The account must exist. Inactive accounts remain available for historical context.

Success:

```json
{
  "message": "Email sent successfully."
}
```

Success indicates transport acceptance, not verified inbox receipt.

Do not automatically retry a failed manual email request: delivery may have occurred before confirmation/logging failed.

## 11. Submission Notifications

Submitting a journal creates an outbox event transactionally.

An optional backend worker delivers notifications to active managers. The frontend does not call a notification-processing endpoint.

**The worker is disabled by default.** Submitting successfully does not currently guarantee automatic notification delivery until the worker is explicitly enabled.

Activation requires reviewing:

- Mail provider configuration.
- Pending outbox backlog.
- Recipient addresses.
- Approved sending environment.

Per-recipient SENT logs suppress ordinary retries. Resend idempotency keys provide additional bounded protection. SMTP and provider/commit crash windows prevent an unlimited exactly-once email guarantee.

Do not enable notifications as an incidental frontend setup step.

## 12. Error Contract

Expected handled Sprint 3 errors use:

```json
{
  "code": "JRN002",
  "error": "Total debits must equal total credits."
}
```

Messages are resolved from active rows in `journal_error_messages`. Safe fallback text remains available when messages are missing or the database is unavailable.

Frontend behavior:

- Check the HTTP status before treating a response as success.
- Display `error` as plain text, not HTML.
- Use `code` for behavior rather than comparing message wording.
- Display validation errors in red.
- Clear stale errors when corrected input is successfully validated.
- Handle non-JSON/network/proxy errors with an appropriate generic UI message.

### HTTP Statuses

| Status | Typical meaning |
| --- | --- |
| 400 | Invalid input, filter, or database journal validation |
| 403 | Authentication required, role/ownership denial, CSRF failure, or self-approval |
| 404 | Missing journal, line, attachment, account, or recipient |
| 405 | Unsupported HTTP method |
| 409 | Lifecycle conflict, repeated review, or conflicting line number |
| 413 | File/request too large |
| 415 | Unsupported request content type |
| 503 | Database/session/storage unavailable or email delivery unconfirmed |

For compatibility, unauthenticated Sprint 3 requests currently return **403**, not 401.

### Database Message Codes

| Code | Meaning |
| --- | --- |
| JRN001 | At least one debit and one credit required |
| JRN002 | Debits and credits must balance |
| JRN003 | Journal line requires an active account |
| JRN004 | Journal lines locked for the current status |
| JRN005 | Rejection explanation required |
| JRN006 | Review requires PENDING status |
| JRN007 | Invalid line side or amount |
| JRN008 | Journal-header deletion prohibited |
| JRN009 | Account not found |
| JRN010 | Active manager required for review |
| INVALID_REQUEST | Invalid request fields |
| INVALID_FILTER | Invalid filter or pagination |
| FORBIDDEN | Action not permitted |
| NOT_FOUND | Journal, line, or source document not found |
| CONFLICT | Record changed or operation no longer allowed |
| UNAVAILABLE | Request could not be processed |
| SELF_APPROVAL | Manager cannot approve their own journal |
| ATTACHMENT_TYPE | Unsupported or invalid source document |
| ATTACHMENT_SIZE | Source document exceeds limit |
| STORAGE_UNAVAILABLE | Source document storage unavailable |
| EMAIL_RECIPIENT | Invalid, missing, or inactive recipient |
| EMAIL_UNAVAILABLE | Email delivery could not be confirmed |
| CSRF_INVALID | Request token validation failed |
| AUTHENTICATION_REQUIRED | Sign-in required |
| SESSION_UNAVAILABLE | Session validation unavailable |
| UNSUPPORTED_MEDIA_TYPE | Unsupported request content type |
| METHOD_NOT_ALLOWED | Unsupported HTTP method |

The same code may accompany different statuses depending on context. For example, EMAIL_RECIPIENT can indicate a missing recipient (404) or invalid/inactive recipient (400).

## 13. Recommended Frontend Integration Sequence

1. Log in and obtain the post-login CSRF token.
2. Create a draft and save the returned journal ID.
3. Add debit and credit lines using account IDs.
4. Render returned detail/totals; show debits before credits.
5. Upload supporting documents while DRAFT.
6. Submit and refresh the journal status list.
7. In a separate manager session, load PENDING journals.
8. Approve, or reject with a required comment.
9. For rejection, allow the author to correct lines and resubmit.
10. Load the relevant account ledger after approval.
11. Use posting.postReference to open the originating journal.
12. Integrate recipient lookup and account-page email.
13. Refresh affected lists/details after successful mutations.

Use returned server state rather than assuming a status transition succeeded.

## 14. Database and Deployment Notes

The backend requires Phoenix's Sprint 3 schema, views, functions, triggers, and private storage bucket.

Relevant repository files:

- `database/sprint3_journalizing_ledger.sql`
- `database/sprint3_error_messages.sql`

Manually verified in Supabase:

- All three expected Sprint 3 views exist.
- `journal-source-documents` is private.
- All 27 expected error-message rows are active.
- The obsolete DRAFT-only `trg_journal_lines_draft` trigger was removed with approval.
- `trg_bb_s3_guard_line` and `trg_bb_s3_audit_line` remain enabled.

The deployment SQL records the legacy-trigger removal after installing its replacement.

These confirmations do not replace end-to-end testing against the configured shared deployment.

## 15. Verification and Open Items

### Completed Local Verification

- Full backend suite: **454 passed**, zero failures, errors, or skips.
- Additional real HTTP workflow group: **3 scenarios passed separately**.
- No combined 457-case run is claimed.

Coverage includes:

- Actual login, session cookies, and CSRF over loopback HTTP.
- Journal validation and database error text.
- Rejection, correction, and resubmission.
- Approval, self-approval denial, and duplicate-posting prevention.
- Ledger accuracy including initial balances.
- Ownership and role permissions.
- Multipart upload/download with simulated storage.
- Notification/account-email workflows with simulated mail and persisted logs.
- PostgreSQL transaction, concurrency, rollback, audit, and outbox behavior.
- Repeatable error-message seed and legacy-trigger migration checks.

Test classes include:

- `Sprint3ApplicationPostgresTest`
- `Sprint3NetworkPostgresTest`
- `JournalPostgresTest`
- Journal/ledger/attachment/email service and security tests.

### Remaining Integration Checks

- Frontend/browser integration.
- Real Supabase Storage upload/download.
- Actual email provider and inbox delivery.
- Shared-environment correction/resubmission and ledger workflows.
- Explicit notification worker activation after backlog/recipient review.

### Known Limitations

- Attachment rollback cleanup is best effort. Durable recovery after storage outages or process crashes requires coordination with Phoenix.
- Reset retains attachments; no attachment delete/replace API exists.
- Offset pages may shift when records change between requests.
- Notifications remain disabled by default.
- Manual account-email requests are not automatically retried.
- File validation is not malware scanning.
- Local network tests do not verify every deployed proxy/container upload limit.

Frontend integration issues should include the endpoint, method, status, safe response body, expected behavior, and reproduction steps. Do not include passwords, service keys, cookies, or CSRF tokens in shared reports.
````
