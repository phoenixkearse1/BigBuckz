-- Read-only diagnostics for the 2026-11-10 draft deletion bug.
-- Does NOT change journal entries, triggers, functions, or ledger records.
-- The old guard rejects ALL journal header DELETE operations, including DRAFT.
SELECT
  CASE
    WHEN pg_get_functiondef('public.bb_s3_guard_journal_header()'::regprocedure)
         ILIKE '%JRN008: Journal headers cannot be deleted%'
      THEN 'OLD GUARD: run the reviewed delete_draft_journal_migration.sql'
    WHEN pg_get_functiondef('public.bb_s3_guard_journal_header()'::regprocedure)
         ILIKE '%Only unposted DRAFT journal headers can be deleted%'
      THEN 'UPDATED GUARD: investigate other blocking constraints'
    ELSE 'UNKNOWN GUARD: inspect function before changing production'
  END AS deletion_guard_status;

SELECT tgname AS trigger_name,
       tgenabled AS enabled_mode,
       pg_get_triggerdef(oid) AS trigger_definition
FROM pg_trigger
WHERE tgrelid='public.journal_entries'::regclass
  AND NOT tgisinternal
ORDER BY tgname;

-- Optional: see the complete function body if diagnostics indicate old/unknown.
SELECT pg_get_functiondef(
  'public.bb_s3_guard_journal_header()'::regprocedure
) AS current_guard_definition;
