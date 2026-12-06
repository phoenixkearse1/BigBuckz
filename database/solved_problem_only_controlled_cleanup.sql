-- BIGBUCKZ / SWE 4713 - controlled one-time removal of non-solved-problem accounting activity
-- GENERATED FROM ACTUAL SUPABASE INVENTORY ON NOVEMBER 19, 2026.
-- DANGEROUS / DESTRUCTIVE. REVIEW AND MAKE AN INDEPENDENT DATABASE BACKUP FIRST.
-- Does not remove or change the 28 original journals (IDs 8..35) or their 67 postings.
-- Does NOT delete users, roles, account catalog, email/login or system records.
-- Saves test accounting rows in an access-restricted archive schema for recovery.
-- Supabase Storage OBJECT BYTES are NOT deleted by this SQL: see object_paths archive.
-- Run only after reviewing the read-only audit in PR #83 and obtaining a full backup.
--
-- If any expectation or integrity check fails, PostgreSQL rolls back the entire operation,
-- including all DELETE statements, trigger enablements and archival table creation.
BEGIN;
SET LOCAL lock_timeout='5s';
SET LOCAL statement_timeout='120s';
SET LOCAL search_path=public,pg_catalog;

-- Stop other journal writers for the duration of this short, one-time migration.
LOCK TABLE public.journal_entries, public.journal_entry_lines, public.ledger_entries,
  public.journal_source_documents, public.journal_notification_outbox,
  public.journal_event_log, public.journal_attachments,
  public.journal_approval_history, public.journal_notifications,
  public.ledger_postings IN ACCESS EXCLUSIVE MODE;

DO $$
BEGIN
 IF to_regnamespace('bb_cleanup_archive_20261119') IS NOT NULL THEN
   RAISE EXCEPTION 'Cleanup archive already exists: abort instead of running twice';
 END IF;
END $$;

CREATE TEMP TABLE bb_extra_journals (
 id bigint PRIMARY KEY,
 expected_status text NOT NULL
) ON COMMIT DROP;
INSERT INTO bb_extra_journals(id,expected_status) VALUES
 (4,'APPROVED'),
 (5,'APPROVED'),
 (6,'DRAFT'),
 (7,'DRAFT'),
 (41,'APPROVED'),
 (42,'REJECTED'),
 (43,'DRAFT'),
 (44,'PENDING'),
 (45,'REJECTED'),
 (46,'PENDING'),
 (47,'DRAFT'),
 (48,'REJECTED'),
 (49,'REJECTED'),
 (50,'APPROVED'),
 (52,'DRAFT'),
 (53,'PENDING'),
 (56,'DRAFT'),
 (57,'DRAFT');

-- Full original fixture from tests/e2e/sprint3/solved-problem.json.
-- Match each expected journal ID, date, account name, debit/credit direction, amount,
-- retaining duplicates through EXCEPT ALL.
CREATE TEMP TABLE bb_expected_lines (
 journal_id bigint, entry_date date, account_name text, side text, amount numeric(18,2)
) ON COMMIT DROP;
INSERT INTO bb_expected_lines VALUES
 (8,DATE '2010-04-04','Cash','DEBIT',10000.00),
 (8,DATE '2010-04-04','Accounts Receivable','DEBIT',1500.00),
 (8,DATE '2010-04-04','Supplies','DEBIT',1250.00),
 (8,DATE '2010-04-04','Office Equipment','DEBIT',7500.00),
 (8,DATE '2010-04-04','Contributed Capital','CREDIT',20250.00),
 (9,DATE '2010-04-04','Prepaid Rent','DEBIT',4500.00),
 (9,DATE '2010-04-04','Cash','CREDIT',4500.00),
 (10,DATE '2010-04-04','Prepaid Insurance','DEBIT',1800.00),
 (10,DATE '2010-04-04','Cash','CREDIT',1800.00),
 (11,DATE '2010-04-06','Cash','DEBIT',3000.00),
 (11,DATE '2010-04-06','Unearned Revenue','CREDIT',3000.00),
 (12,DATE '2010-04-07','Office Equipment','DEBIT',1800.00),
 (12,DATE '2010-04-07','Accounts Payable','CREDIT',1800.00),
 (13,DATE '2010-04-08','Cash','DEBIT',800.00),
 (13,DATE '2010-04-08','Accounts Receivable','CREDIT',800.00),
 (14,DATE '2010-04-11','Advertising Expense','DEBIT',120.00),
 (14,DATE '2010-04-11','Cash','CREDIT',120.00),
 (15,DATE '2010-04-12','Accounts Payable','DEBIT',800.00),
 (15,DATE '2010-04-12','Cash','CREDIT',800.00),
 (16,DATE '2010-04-15','Accounts Receivable','DEBIT',2250.00),
 (16,DATE '2010-04-15','Service Revenue','CREDIT',2250.00),
 (17,DATE '2010-04-15','Salaries Expense','DEBIT',400.00),
 (17,DATE '2010-04-15','Cash','CREDIT',400.00),
 (18,DATE '2010-04-15','Cash','DEBIT',3175.00),
 (18,DATE '2010-04-15','Service Revenue','CREDIT',3175.00),
 (19,DATE '2010-04-18','Supplies','DEBIT',750.00),
 (19,DATE '2010-04-18','Cash','CREDIT',750.00),
 (20,DATE '2010-04-22','Accounts Receivable','DEBIT',1100.00),
 (20,DATE '2010-04-22','Service Revenue','CREDIT',1100.00),
 (21,DATE '2010-04-22','Cash','DEBIT',1850.00),
 (21,DATE '2010-04-22','Service Revenue','CREDIT',1850.00),
 (22,DATE '2010-04-25','Cash','DEBIT',1600.00),
 (22,DATE '2010-04-25','Accounts Receivable','CREDIT',1600.00),
 (23,DATE '2010-04-27','Salaries Expense','DEBIT',400.00),
 (23,DATE '2010-04-27','Cash','CREDIT',400.00),
 (24,DATE '2010-04-28','Telephone Expense','DEBIT',130.00),
 (24,DATE '2010-04-28','Cash','CREDIT',130.00),
 (25,DATE '2010-04-29','Utilities Expense','DEBIT',200.00),
 (25,DATE '2010-04-29','Cash','CREDIT',200.00),
 (26,DATE '2010-04-29','Cash','DEBIT',2050.00),
 (26,DATE '2010-04-29','Service Revenue','CREDIT',2050.00),
 (27,DATE '2010-04-29','Accounts Receivable','DEBIT',1000.00),
 (27,DATE '2010-04-29','Service Revenue','CREDIT',1000.00),
 (28,DATE '2010-04-29','Salaries Expense','DEBIT',4500.00),
 (28,DATE '2010-04-29','Cash','CREDIT',4500.00),
 (29,DATE '2010-04-30','Insurance Expense','DEBIT',150.00),
 (29,DATE '2010-04-30','Prepaid Insurance','CREDIT',150.00),
 (30,DATE '2010-04-30','Supplies Expense','DEBIT',980.00),
 (30,DATE '2010-04-30','Supplies','CREDIT',980.00),
 (31,DATE '2010-04-30','Depreciation Expense','DEBIT',500.00),
 (31,DATE '2010-04-30','Accumulated Depreciation','CREDIT',500.00),
 (32,DATE '2010-04-30','Salaries Expense','DEBIT',20.00),
 (32,DATE '2010-04-30','Salaries Payable','CREDIT',20.00),
 (33,DATE '2010-04-30','Rent Expense','DEBIT',1500.00),
 (33,DATE '2010-04-30','Prepaid Rent','CREDIT',1500.00),
 (34,DATE '2010-04-30','Unearned Revenue','DEBIT',2000.00),
 (34,DATE '2010-04-30','Service Revenue','CREDIT',2000.00),
 (35,DATE '2010-04-30','Service Revenue','DEBIT',13425.00),
 (35,DATE '2010-04-30','Insurance Expense','CREDIT',150.00),
 (35,DATE '2010-04-30','Depreciation Expense','CREDIT',500.00),
 (35,DATE '2010-04-30','Rent Expense','CREDIT',1500.00),
 (35,DATE '2010-04-30','Supplies Expense','CREDIT',980.00),
 (35,DATE '2010-04-30','Salaries Expense','CREDIT',5320.00),
 (35,DATE '2010-04-30','Telephone Expense','CREDIT',130.00),
 (35,DATE '2010-04-30','Utilities Expense','CREDIT',200.00),
 (35,DATE '2010-04-30','Advertising Expense','CREDIT',120.00),
 (35,DATE '2010-04-30','Retained Earnings','CREDIT',4525.00);

DO $$
DECLARE n integer; delta integer; s record;
BEGIN
 SELECT count(*) INTO n FROM public.journal_entries WHERE id NOT BETWEEN 8 AND 35;
 IF n<>18 THEN RAISE EXCEPTION 'Expected 18 extra journals, got %; re-run audit',n; END IF;
 IF EXISTS (
   SELECT 1 FROM bb_extra_journals e
   LEFT JOIN public.journal_entries j ON j.id=e.id
   WHERE j.id IS NULL OR j.status<>e.expected_status
 ) OR EXISTS (
   SELECT 1 FROM public.journal_entries j
   WHERE j.id NOT BETWEEN 8 AND 35
     AND NOT EXISTS(SELECT 1 FROM bb_extra_journals e WHERE e.id=j.id)
 ) THEN RAISE EXCEPTION 'Extra journal identities/statuses differ from reviewed inventory'; END IF;

 IF (SELECT count(*) FROM public.journal_entries WHERE id BETWEEN 8 AND 35 AND status='APPROVED')<>28
    OR (SELECT count(*) FROM public.journal_entry_lines WHERE journal_entry_id BETWEEN 8 AND 35)<>67
    OR (SELECT count(*) FROM public.ledger_entries WHERE journal_entry_id BETWEEN 8 AND 35)<>67
    OR (SELECT count(*) FROM bb_expected_lines)<>67
 THEN RAISE EXCEPTION 'Original 28 approved journals / 67 postings precondition failed'; END IF;

 SELECT COUNT(*) INTO delta FROM (
   (SELECT e.journal_id,e.entry_date,e.account_name,e.side,e.amount
    FROM bb_expected_lines e
    EXCEPT ALL
    SELECT j.id,j.entry_date,a.account_name,l.side,l.amount
    FROM public.journal_entries j JOIN public.journal_entry_lines l ON l.journal_entry_id=j.id
    JOIN public.accounts a ON a.id=l.account_id
    WHERE j.id BETWEEN 8 AND 35)
   UNION ALL
   (SELECT j.id,j.entry_date,a.account_name,l.side,l.amount
    FROM public.journal_entries j JOIN public.journal_entry_lines l ON l.journal_entry_id=j.id
    JOIN public.accounts a ON a.id=l.account_id
    WHERE j.id BETWEEN 8 AND 35
    EXCEPT ALL
    SELECT e.journal_id,e.entry_date,e.account_name,e.side,e.amount
    FROM bb_expected_lines e)
 ) mismatch;
 IF delta<>0 THEN RAISE EXCEPTION 'Original journal lines diverge from solved-problem fixture: %',delta; END IF;

 IF (SELECT count(*) FROM public.ledger_entries l JOIN bb_extra_journals e ON e.id=l.journal_entry_id)<>8
 THEN RAISE EXCEPTION 'Expected exactly 8 extra ledger postings; re-run audit'; END IF;
 IF (SELECT count(*) FROM public.journal_source_documents d JOIN bb_extra_journals e ON e.id=d.journal_entry_id)<>86
 THEN RAISE EXCEPTION 'Expected exactly 86 extra document metadata records; re-run audit'; END IF;

 -- The five additional legacy FKs were discovered with the Supabase
 -- production pg_constraint audit. Verify their exact names and key fields;
 -- no blanket schema/table exemptions and no foreign-key trigger disablement.
 IF EXISTS (
  SELECT 1 FROM pg_constraint fk
  WHERE fk.contype='f'
    AND fk.confrelid IN (
       'public.journal_entries'::regclass,
       'public.journal_entry_lines'::regclass,
       'public.ledger_entries'::regclass)
    AND fk.conname NOT IN (
       'journal_approval_history_journal_entry_id_fkey',
       'journal_attachments_journal_entry_id_fkey',
       'journal_notifications_journal_entry_id_fkey',
       'ledger_postings_journal_entry_id_fkey',
       'ledger_postings_journal_entry_line_id_fkey')
    AND fk.conrelid NOT IN (
       'public.journal_entry_lines'::regclass,
       'public.ledger_entries'::regclass,
       'public.journal_source_documents'::regclass,
       'public.journal_notification_outbox'::regclass,
       'public.bb_s4_closing_journals'::regclass)
 ) THEN RAISE EXCEPTION 'Unknown foreign key dependency discovered; revise cleanup plan'; END IF;
 IF (
  SELECT count(*) FROM pg_constraint fk
  WHERE fk.contype='f' AND fk.conname IN (
       'journal_approval_history_journal_entry_id_fkey',
       'journal_attachments_journal_entry_id_fkey',
       'journal_notifications_journal_entry_id_fkey',
       'ledger_postings_journal_entry_id_fkey',
       'ledger_postings_journal_entry_line_id_fkey')
 )<>5 THEN RAISE EXCEPTION 'Expected five legacy journal foreign keys; schema changed'; END IF;
 IF EXISTS (
  SELECT 1 FROM pg_constraint fk
  WHERE fk.contype='f' AND fk.conname IN (
       'journal_approval_history_journal_entry_id_fkey',
       'journal_attachments_journal_entry_id_fkey',
       'journal_notifications_journal_entry_id_fkey',
       'ledger_postings_journal_entry_id_fkey',
       'ledger_postings_journal_entry_line_id_fkey')
   AND (
     fk.confrelid NOT IN ('public.journal_entries'::regclass,'public.journal_entry_lines'::regclass)
     OR fk.conrelid NOT IN (
       'public.journal_approval_history'::regclass,
       'public.journal_attachments'::regclass,
       'public.journal_notifications'::regclass,
       'public.ledger_postings'::regclass)
   )
 ) THEN RAISE EXCEPTION 'Legacy journal FK targets differ from reviewed inventory'; END IF;

 SELECT * INTO s FROM public.bb_s4_financial_summary(DATE '2010-04-01',DATE '2010-04-30');
 IF s.trial_debits<>36195 OR s.trial_credits<>36195
    OR s.revenue<>13425 OR s.expenses<>8900 OR s.net_income<>4525
    OR s.assets<>26795 OR s.liabilities<>2020 OR s.equity<>24775
 THEN RAISE EXCEPTION 'Baseline April 2010 totals already differ; abort cleanup'; END IF;
END $$;

CREATE SCHEMA bb_cleanup_archive_20261119;
REVOKE ALL ON SCHEMA bb_cleanup_archive_20261119 FROM PUBLIC,anon,authenticated;

-- Archive all affected records BEFORE deleting them. No application views
-- use this schema. Archive remains for manual recovery if ever needed.
CREATE TABLE bb_cleanup_archive_20261119.journal_entries AS
 SELECT j.* FROM public.journal_entries j JOIN bb_extra_journals x ON x.id=j.id;
CREATE TABLE bb_cleanup_archive_20261119.journal_entry_lines AS
 SELECT l.* FROM public.journal_entry_lines l JOIN bb_extra_journals x ON x.id=l.journal_entry_id;
CREATE TABLE bb_cleanup_archive_20261119.ledger_entries AS
 SELECT l.* FROM public.ledger_entries l JOIN bb_extra_journals x ON x.id=l.journal_entry_id;
CREATE TABLE bb_cleanup_archive_20261119.journal_source_documents AS
 SELECT d.* FROM public.journal_source_documents d JOIN bb_extra_journals x ON x.id=d.journal_entry_id;
CREATE TABLE bb_cleanup_archive_20261119.journal_notification_outbox AS
 SELECT n.* FROM public.journal_notification_outbox n JOIN bb_extra_journals x ON x.id=n.journal_entry_id;
CREATE TABLE bb_cleanup_archive_20261119.journal_event_log AS
 SELECT a.* FROM public.journal_event_log a WHERE
 (a.entity_name='journal_entries' AND EXISTS(
   SELECT 1 FROM bb_extra_journals x WHERE x.id=a.entity_id))
 OR
 (a.entity_name='journal_entry_lines' AND EXISTS(
   SELECT 1 FROM public.journal_entry_lines l JOIN bb_extra_journals x
   ON x.id=l.journal_entry_id WHERE l.id=a.entity_id));
-- These legacy tables were found by Supabase FK introspection on Nov 19.
-- Archive their EXACT rows before deletion; never touch originals' legacy data.
CREATE TABLE bb_cleanup_archive_20261119.journal_attachments AS
 SELECT a.* FROM public.journal_attachments a
 JOIN bb_extra_journals x ON x.id=a.journal_entry_id;
CREATE TABLE bb_cleanup_archive_20261119.journal_approval_history AS
 SELECT a.* FROM public.journal_approval_history a
 JOIN bb_extra_journals x ON x.id=a.journal_entry_id;
CREATE TABLE bb_cleanup_archive_20261119.journal_notifications AS
 SELECT a.* FROM public.journal_notifications a
 JOIN bb_extra_journals x ON x.id=a.journal_entry_id;
CREATE TABLE bb_cleanup_archive_20261119.ledger_postings AS
 SELECT p.* FROM public.ledger_postings p
 WHERE EXISTS(SELECT 1 FROM bb_extra_journals x WHERE x.id=p.journal_entry_id)
    OR EXISTS(SELECT 1 FROM public.journal_entry_lines l
              JOIN bb_extra_journals x ON x.id=l.journal_entry_id
              WHERE l.id=p.journal_entry_line_id);

CREATE TABLE bb_cleanup_archive_20261119.object_paths AS
 SELECT id AS document_id, journal_entry_id, storage_bucket,storage_object_path
 FROM bb_cleanup_archive_20261119.journal_source_documents;
CREATE TABLE bb_cleanup_archive_20261119.cleanup_manifest AS
 SELECT now()::timestamptz AS archived_at,
 (SELECT count(*) FROM bb_extra_journals) AS journal_count,
 (SELECT count(*) FROM bb_cleanup_archive_20261119.journal_entry_lines) AS journal_lines,
 (SELECT count(*) FROM bb_cleanup_archive_20261119.ledger_entries) AS ledger_postings,
 (SELECT count(*) FROM bb_cleanup_archive_20261119.journal_source_documents) AS attachment_metadata,
 (SELECT count(*) FROM bb_cleanup_archive_20261119.journal_notification_outbox) AS notifications,
 (SELECT count(*) FROM bb_cleanup_archive_20261119.journal_event_log) AS audit_events,
 (SELECT count(*) FROM bb_cleanup_archive_20261119.journal_attachments) AS legacy_attachments,
 (SELECT count(*) FROM bb_cleanup_archive_20261119.journal_approval_history) AS legacy_approvals,
 (SELECT count(*) FROM bb_cleanup_archive_20261119.journal_notifications) AS legacy_notifications,
 (SELECT count(*) FROM bb_cleanup_archive_20261119.ledger_postings) AS legacy_ledger_postings;

REVOKE ALL ON ALL TABLES IN SCHEMA bb_cleanup_archive_20261119 FROM PUBLIC,anon,authenticated;

-- Exact guards for this archival operation ONLY. Do not disable FK/constraint
-- triggers or modify the trigger functions. Transactional ALTERs restore on rollback.
ALTER TABLE public.ledger_entries DISABLE TRIGGER trg_bb_s3_ledger_immutable;
ALTER TABLE public.journal_entry_lines DISABLE TRIGGER trg_bb_s3_guard_line;
ALTER TABLE public.journal_entry_lines DISABLE TRIGGER trg_bb_s3_audit_line;
ALTER TABLE public.journal_entries DISABLE TRIGGER trg_bb_s3_guard_header;
ALTER TABLE public.journal_entries DISABLE TRIGGER trg_bb_s3_audit_header;

-- Delete only legacy children of extra journals, before parent rows.
-- FK constraints stay ENABLED. If legacy triggers enforce immutability, abort
-- and roll back rather than bypassing unknown application protections.
DELETE FROM public.ledger_postings p
 WHERE EXISTS(SELECT 1 FROM bb_extra_journals x WHERE x.id=p.journal_entry_id)
    OR EXISTS(SELECT 1 FROM bb_cleanup_archive_20261119.journal_entry_lines l
              WHERE l.id=p.journal_entry_line_id);
DELETE FROM public.journal_approval_history a USING bb_extra_journals x
 WHERE a.journal_entry_id=x.id;
DELETE FROM public.journal_attachments a USING bb_extra_journals x
 WHERE a.journal_entry_id=x.id;
DELETE FROM public.journal_notifications a USING bb_extra_journals x
 WHERE a.journal_entry_id=x.id;

DELETE FROM public.journal_event_log a
 WHERE (a.entity_name='journal_entries' AND EXISTS(
   SELECT 1 FROM bb_extra_journals x WHERE x.id=a.entity_id))
 OR (a.entity_name='journal_entry_lines' AND EXISTS(
   SELECT 1 FROM bb_cleanup_archive_20261119.journal_entry_lines l WHERE l.id=a.entity_id));
DELETE FROM public.journal_notification_outbox n USING bb_extra_journals x
 WHERE n.journal_entry_id=x.id;
DELETE FROM public.journal_source_documents d USING bb_extra_journals x
 WHERE d.journal_entry_id=x.id;
DELETE FROM public.ledger_entries l USING bb_extra_journals x
 WHERE l.journal_entry_id=x.id;
DELETE FROM public.journal_entry_lines l USING bb_extra_journals x
 WHERE l.journal_entry_id=x.id;
DELETE FROM public.journal_entries j USING bb_extra_journals x
 WHERE j.id=x.id;

ALTER TABLE public.journal_entries ENABLE TRIGGER trg_bb_s3_audit_header;
ALTER TABLE public.journal_entries ENABLE TRIGGER trg_bb_s3_guard_header;
ALTER TABLE public.journal_entry_lines ENABLE TRIGGER trg_bb_s3_audit_line;
ALTER TABLE public.journal_entry_lines ENABLE TRIGGER trg_bb_s3_guard_line;
ALTER TABLE public.ledger_entries ENABLE TRIGGER trg_bb_s3_ledger_immutable;

-- Account balances in the original exercise must still match, and no
-- nonfixture accounting transactions remain. This includes the closing JE #35.
DO $$
DECLARE s record;
BEGIN
 IF (SELECT count(*) FROM public.journal_entries)<>28
    OR (SELECT count(*) FROM public.journal_entry_lines)<>67
    OR (SELECT count(*) FROM public.ledger_entries)<>67
    OR (SELECT count(*) FROM public.journal_entries WHERE id NOT BETWEEN 8 AND 35)<>0
    OR (SELECT count(*) FROM public.journal_attachments a JOIN bb_extra_journals x ON x.id=a.journal_entry_id)<>0
    OR (SELECT count(*) FROM public.journal_approval_history a JOIN bb_extra_journals x ON x.id=a.journal_entry_id)<>0
    OR (SELECT count(*) FROM public.journal_notifications a JOIN bb_extra_journals x ON x.id=a.journal_entry_id)<>0
    OR (SELECT count(*) FROM public.ledger_postings p
       WHERE EXISTS(SELECT 1 FROM bb_extra_journals x WHERE x.id=p.journal_entry_id)
          OR EXISTS(SELECT 1 FROM bb_cleanup_archive_20261119.journal_entry_lines l
                    WHERE l.id=p.journal_entry_line_id))<>0
 THEN RAISE EXCEPTION 'Post-cleanup journal/ledger row counts mismatch; rolled back'; END IF;
 SELECT * INTO s FROM public.bb_s4_financial_summary(DATE '2010-04-01',DATE '2010-04-30');
 IF s.trial_debits<>36195 OR s.trial_credits<>36195
    OR s.revenue<>13425 OR s.expenses<>8900 OR s.net_income<>4525
    OR s.assets<>26795 OR s.liabilities<>2020 OR s.equity<>24775
    OR s.balance_sheet_difference<>0 THEN
 RAISE EXCEPTION 'Post-cleanup accounting invariants failed; rolled back'; END IF;
END $$;
COMMIT;

-- AFTER SUCCESS ONLY: verify no nonfixture records and review the archive:
-- SELECT * FROM bb_cleanup_archive_20261119.cleanup_manifest;
-- SELECT * FROM bb_cleanup_archive_20261119.object_paths ORDER BY journal_entry_id,document_id;
-- SELECT count(*) AS remaining_journals FROM public.journal_entries;
-- SELECT * FROM public.bb_s4_financial_summary(DATE '2010-04-01',DATE '2010-04-30');
--
-- IMPORTANT: SQL removes the *database pointers* to 86 test document objects,
-- NOT the actual file bytes in Supabase Storage. Export object_paths and
-- remove those objects using the Supabase Storage API/SDK (NOT DELETE FROM
-- storage.objects), only after reviewing and backing up required files.
