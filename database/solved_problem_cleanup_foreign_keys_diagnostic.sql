-- READ ONLY: inspect foreign key constraints which block the precise nonfixture-journal cleanup.
-- Run in Supabase SQL editor. Never disable/remove constraints based on this list alone.
SELECT
  n.nspname AS dependent_schema,
  tbl.relname AS dependent_table,
  con.conname AS foreign_key_name,
  pg_get_constraintdef(con.oid) AS foreign_key_definition,
  ref_ns.nspname AS referenced_schema,
  ref_tbl.relname AS referenced_table,
  con.confdeltype AS on_delete_code,
  CASE con.confdeltype
    WHEN 'a' THEN 'NO ACTION' WHEN 'r' THEN 'RESTRICT'
    WHEN 'c' THEN 'CASCADE' WHEN 'n' THEN 'SET NULL'
    WHEN 'd' THEN 'SET DEFAULT' END AS on_delete_action
FROM pg_constraint con
JOIN pg_class tbl ON tbl.oid=con.conrelid
JOIN pg_namespace n ON n.oid=tbl.relnamespace
JOIN pg_class ref_tbl ON ref_tbl.oid=con.confrelid
JOIN pg_namespace ref_ns ON ref_ns.oid=ref_tbl.relnamespace
WHERE con.contype='f'
  AND con.confrelid IN (
    'public.journal_entries'::regclass,
    'public.journal_entry_lines'::regclass,
    'public.ledger_entries'::regclass
  )
ORDER BY referenced_table, dependent_schema, dependent_table,foreign_key_name;

-- Optional: see which dependencies are not in the cleanup script's currently
-- reviewed allowlist. These are why PR #84 halted safely.
SELECT con.conname, con.conrelid::regclass AS dependent_table,
       con.confrelid::regclass AS referenced_table,
       pg_get_constraintdef(con.oid) AS constraint_definition
FROM pg_constraint con
WHERE con.contype='f'
 AND con.confrelid IN (
   'public.journal_entries'::regclass,
   'public.journal_entry_lines'::regclass,
   'public.ledger_entries'::regclass)
 AND con.conrelid NOT IN (
   'public.journal_entry_lines'::regclass,
   'public.ledger_entries'::regclass,
   'public.journal_source_documents'::regclass,
   'public.journal_notification_outbox'::regclass,
   'public.bb_s4_closing_journals'::regclass
 )
ORDER BY con.conrelid::regclass::text;
