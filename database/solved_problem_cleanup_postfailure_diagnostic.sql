-- Read-only after SQL Editor error 42P01 bb_extra_journals missing.
-- Run this single SELECT as one selection, no transaction, no changes.
-- State before any retry; do NOT infer rollback solely from error text.
SELECT
  (SELECT count(*) FROM public.journal_entries) AS journal_count,
  (SELECT count(*) FROM public.journal_entries WHERE id BETWEEN 8 AND 35) AS original_journal_count,
  (SELECT count(*) FROM public.journal_entries WHERE id NOT BETWEEN 8 AND 35) AS extra_journal_count,
  (SELECT count(*) FROM public.journal_entry_lines) AS journal_line_count,
  (SELECT count(*) FROM public.ledger_entries) AS ledger_posting_count,
  (SELECT count(*) FROM public.journal_source_documents) AS source_document_metadata_count,
  to_regnamespace('bb_cleanup_archive_20261119') IS NOT NULL AS cleanup_archive_exists,
  (SELECT count(*) FROM pg_trigger
   WHERE tgrelid='public.ledger_entries'::regclass
     AND tgname='trg_bb_s3_ledger_immutable' AND tgenabled='O') AS immutable_ledger_trigger_enabled,
  (SELECT count(*) FROM pg_trigger
   WHERE tgrelid='public.journal_entries'::regclass
     AND tgname='trg_bb_s3_guard_header' AND tgenabled='O') AS journal_header_guard_enabled,
  (SELECT count(*) FROM pg_trigger
   WHERE tgrelid='public.journal_entry_lines'::regclass
     AND tgname='trg_bb_s3_guard_line' AND tgenabled='O') AS journal_line_guard_enabled;

-- If archive exists unexpectedly, stop. Do not run destructive cleanup twice;
-- send the counts above before taking further action.
