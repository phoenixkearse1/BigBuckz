# Sprint 3: Spring Boot ↔ Supabase handoff

Branch: `phoenix/sprint3-jdbc-integration`. These are persistence-layer building blocks, **not live HTTP endpoints**.

## Included
- `JournalRepository` — create draft; list/find journal summaries; pending queue; update draft; submit; approve; reject; audit attribution.
- `JournalLineRepository` — insert/list/get/update/delete debit-credit lines, using the existing `side` and `amount` schema.
- `LedgerRepository` — account ledger and ledger postings by originating journal ID.
- Request/response records in `dto/` and isolated repository unit tests.

All queries use the **deployed** `database/sprint3_journalizing_ledger.sql` schema and views:
`v_bb_s3_journal_totals`, `v_bb_s3_pending_journals`, `v_bb_s3_ledger`.

## For Jaymin: service/controller tasks
Implement session-authenticated Spring Boot controllers and a service using these repositories; NEVER accept acting user IDs from the request body. Resolve them from the authenticated `User` and enforce:
- ADMIN/MANAGER/ACCOUNTANT read permissions as agreed;
- ACCOUNTANT or MANAGER journal creation and submission;
- only MANAGER journal approval and rejection, and ideally no self-approval;
- authors cannot mutate another person's journal unless explicitly permitted;
- prevent insecure direct object access to files and records;
- CSRF protection for all journal mutation endpoints (extend existing `SecurityConfig` matcher).

**Recommended API paths** (not yet implemented):
- `POST /api/journals` create draft
- `POST /api/journals/{id}/lines` add line
- `GET /api/journals`, `GET /api/journals/{id}`
- `PUT /api/journals/{id}/submit`
- `PUT /api/journals/{id}/approve`, `PUT /api/journals/{id}/reject`
- `GET /api/journals/pending`
- `GET /api/accounts/{id}/ledger`

### Critical transactional sequence
In a `@Transactional` service method:
1. Call `journalRepository.setAuditActor(authenticatedUser.getId())` so audit triggers attribute writes accurately.
2. Create journal draft via repository; insert all debit and credit lines through `JournalLineRepository`.
3. Later submit using `submit(id)`. DB validates at least one debit and credit, and exact equality.
4. Manager approves or rejects using authenticated manager user ID. The DB checks active MANAGER and writes approved lines to `ledger_entries` via trigger. **Do not insert ledger rows directly from Java**.
5. Check the affected row count: 0 means not found or invalid status; map to appropriate 404/409.

Journal rows are never deleted; rejected journal lines may be edited and resubmitted. Once approved, journal and ledger are immutable.

### Source documents
Use private Supabase Storage bucket `journal-source-documents` for binary files and `journal_source_documents` for metadata. Implement upload/download through the backend with authorization and validated content size/type; do not expose public unrestricted URLs.

### Notifications
`journal_notification_outbox` is a transactional event queue, not an email sender. Backend service should pick unprocessed events, deliver email, and mark processed with idempotency/duplicate protection.

### Financial balance caveat
`v_bb_s3_ledger.posted_running_balance` calculates posted changes only. The Sprint 2 account `initial_balance` is NOT included. Confirm policy before showing it as full ledger balance.

## Tests
`backend/src/test/java/com/bigbuckz/repository/Sprint3RepositoryTest.java` contains mock JDBC tests. Run from `backend/` with `./mvnw test` (Unix/macOS) or `mvnw.cmd test` (Windows). Actual database integration should run against disposable PostgreSQL, **not production Supabase**, because real journal records are immutable and tests may create audit/outbox rows. The SQL verification is rollback-only in `database/sprint3_verification.sql`.

## Not completed in this PR
Controllers, service transactions, auth permissions, file upload, email worker, full integration testing. Do not merge until Java build/test verification and review.
