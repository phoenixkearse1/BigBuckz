# Sprint 4 — Email delivery fix and private evidence upload runbook

## 1. Admin → Email Users

The Admin `POST /api/admin/users/{id}/email` endpoint now returns explicit outcomes:
- **200**: the configured email service accepted the send, and its existing `email_log` entry was marked SENT
- **400**: missing or malformed subject/message/recipient address
- **422**: recipient is using a demonstration-only domain (`.test`, `.invalid`, `.example`, `example.com`, `example.net`, `example.org`, or `localhost`)
- **503**: email provider/SMTP delivery was unavailable; the frontend displays a safe, actionable error instead of a generic Internal Server Error

**Important:** a 200 from an email provider does not guarantee inbox delivery. Check recipient inbox, spam folder and provider delivery logs. `manny.manager@bigbuckz.test` is a demo address and cannot receive real mail.

### Actual deliverability configuration (requires account owner)

Check Render backend environment variables:
- `RESEND_API_KEY` — if configured, sends through Resend API; if absent, uses configured SMTP
- `RESEND_FROM_EMAIL` — must be an address on a domain verified in your Resend account for delivery to arbitrary real recipients

The default `BigBuckz <onboarding@resend.dev>` is a **test sender** with recipient restrictions. To test delivery to Manager/Accountant mailboxes, first verify a domain you control with your email provider and change the sender in Render. **Do not put an API key into GitHub code or expose it in screenshots**.

### Controlled email acceptance

1. Verify the recipient in User Management uses a real email address you control.
2. Send a harmless test message from Admin Email Users and confirm 200 + inbox receipt; do not use `.test` addresses.
3. Select a `.test` demo recipient; confirm 422 with a clear error and no email delivery attempt.
4. Simulate provider failure in unit tests; confirm 503 and no credentials/provider response exposed.
5. Test normal financial-report delivery separately with a Manager login and an actual verified recipient.
6. Preserve a redacted screenshot, HTTP status, email log status and provider delivery status; never store real inbox content or access tokens publicly.

## 2. Sprint 4 screenshot evidence outside GitHub Actions storage

Workflow: `.github/workflows/sprint4-evidence.yml`. After merging this change, run `Sprint 4 Browser Evidence (Read Only)` manually with `confirm_readonly=YES`.

The workflow continues to execute the **168 read-only browser tests**, writes pass/fail totals and failed test IDs to the job summary, and uploads screenshot/JSON/JUnit/HTML data to your **private S3-compatible bucket** if configured. There is **no dependency on GitHub Actions artifact quota**.

### Prerequisites

Create a **private** AWS S3 bucket or S3-compatible bucket (for example Cloudflare R2) and an access key that can write/read **only** that evidence prefix. Disable public access; avoid using a root key.

GitHub repository **Actions variables**:
- `BIGBUCKZ_SPRINT4_EVIDENCE_BUCKET`: private bucket name (**required** for external upload)
- `BIGBUCKZ_EVIDENCE_REGION`: provider's region (default `us-east-1`)
- `BIGBUCKZ_EVIDENCE_S3_ENDPOINT`: S3-compatible HTTPS endpoint; blank for AWS S3
- `BIGBUCKZ_SPRINT4_API_URL`: existing Render backend origin
- `BIGBUCKZ_ENABLE_EVIDENCE_UPLOAD`: leave unset/false while GitHub artifact quota is exhausted

GitHub repository **Actions secrets**:
- `BIGBUCKZ_EVIDENCE_ACCESS_KEY_ID`
- `BIGBUCKZ_EVIDENCE_SECRET_ACCESS_KEY`
- Existing `BIGBUCKZ_E2E_{ADMIN,MANAGER,ACCOUNTANT}_{USERNAME,PASSWORD}` credentials remain reused

The workflow uploads with encryption requested and no public ACL. Final keys:
`s3://<bucket>/bigbuckz/sprint4/run-<run_id>-attempt-<attempt>/`

### What cannot happen automatically

- A private bucket/credentials must exist first. This repository change **does not create a storage account** or authenticate you to AWS/R2.
- The assistant cannot trigger a new `workflow_dispatch` with the available GitHub connector. A repository owner runs it after merge.
- The run is safe/read-only: **no adjusting journal or email-send transactions** are executed. The 70 write-gated accounting cases in the 181-case matrix remain separate work.
- If bucket variables are not set, screenshots exist only on the ephemeral runner and will **not** be preserved after the job. Do not run for evidence before configuring storage.

### Evidence security

Screenshots may include names, account metadata and report values. Keep the bucket private, limit IAM permissions to the Sprint 4 prefix, use short retention policies after submission and avoid printing secrets in logs. Verify storage access by listing objects using your own account credentials after the first run.
