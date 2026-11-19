# Sprint 4 – mandatory journal source documents

## Professor feedback
Each newly submitted STANDARD or ADJUSTING journal must include at least one previously uploaded supporting source document. A draft may exist without any attachments, but must not transition to PENDING without one. An APPROVED journal must not post if its documents are missing.

## Implementation
- UI: standard and adjusting journals show a source-document-required notice and disable Submit until the persisted attachment list contains one document.
- Spring service: under the locked journal transaction, check a persisted nonempty document record before submission AND approval; return `409 JRN012` with human-readable text if absent.
- PostgreSQL: one narrow BEFORE UPDATE OF status trigger `trg_bb_s4_required_source` checks DRAFT/REJECTED -> PENDING and PENDING -> APPROVED. Trigger is additive and does not alter the pre-existing balancing, audit or posting routines.
- Existing historical APPROVED journals including JE-0035 are not changed or deleted. Reject/resubmit requires a document; saved drafts remain allowed without documents.
- Uploading document must succeed first. Both service and database check the saved metadata; object-storage availability is separately enforced by the existing upload code.

## Deployment order
1. Review and run `database/sprint4_require_source_documents.sql` on the existing Supabase production SQL editor. It changes only error catalog and installs trigger; no historical entry modifications.
2. Validate the trigger exists and `JRN012` is in the catalog using the two read-only SELECT queries at the end of the SQL file.
3. Merge PR and deploy backend+frontend.
4. Try a **new disposable** balanced STANDARD and ADJUSTING draft without a document: Submit stays unavailable in UI, and directly submitting via API must return `409 JRN012`. Upload a valid small PDF, then Submit should succeed. Manager may approve another user's pending journal with retained document. No old approved entries may be modified.
5. Review role permissions, PDF preview vs unsupported Office download, failure messages, source file persistence after refresh, journal audit and ledger posting.
6. Never run DML verification against the April 2010 solved-problem journals.

## Financial data
The production SQL and uploaded April 2010 PDF have already reconciled: adjusted TB $36,195 debit/credit; revenue $13,425, expenses $8,900, net income $4,525, retained earnings $4,525; assets $26,795, liabilities $2,020, equity $24,775; postclose TB $27,295. These totals match tests/e2e/sprint3/solved-problem.json. Historical database journal #35's 10 closing lines and the final adjustment lines were checked against the fixture. The 21 regular entries have not all been independently re-exported line-by-line during this review.
