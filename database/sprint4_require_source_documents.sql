-- BigBuckz Sprint 4 professor feedback — supporting evidence is required
-- for NEW submissions and approvals, both STANDARD and ADJUSTING journals.
-- Safe for existing approved journals; no historical data updates/deletes.
-- Apply once to production Supabase BEFORE deploying the new backend.
BEGIN;
SET LOCAL lock_timeout = '5s';
SET LOCAL statement_timeout = '60s';

DO $$
BEGIN
 IF to_regclass('public.journal_entries') IS NULL OR
    to_regclass('public.journal_source_documents') IS NULL THEN
   RAISE EXCEPTION 'BigBuckz journal schema missing; abort migration';
 END IF;
END $$;

INSERT INTO public.journal_error_messages(error_code,message,active)
VALUES('JRN012','Attach at least one valid source document before submitting this journal.',true)
ON CONFLICT (error_code) DO UPDATE
SET message=EXCLUDED.message, active=true;

-- This separate trigger preserves the existing Sprint 3 state-transition,
-- audit, posting and balancing functions. It examines only new transitions:
-- DRAFT/REJECTED -> PENDING and PENDING -> APPROVED. Legacy APPROVED entries
-- remain untouched. The check is inside the same SQL transaction.
CREATE OR REPLACE FUNCTION public.bb_s4_require_journal_source()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF (OLD.status IN ('DRAFT','REJECTED') AND NEW.status='PENDING')
    OR (OLD.status='PENDING' AND NEW.status='APPROVED') THEN
   IF NOT EXISTS (
      SELECT 1 FROM public.journal_source_documents d
      WHERE d.journal_entry_id=NEW.id
        AND d.file_size_bytes>0
        AND d.storage_object_path IS NOT NULL
   ) THEN
      RAISE EXCEPTION 'JRN012: Supporting source document required';
   END IF;
 END IF;
 RETURN NEW;
END $$;

DROP TRIGGER IF EXISTS trg_bb_s4_required_source ON public.journal_entries;
CREATE TRIGGER trg_bb_s4_required_source
BEFORE UPDATE OF status ON public.journal_entries
FOR EACH ROW EXECUTE FUNCTION public.bb_s4_require_journal_source();

REVOKE ALL ON FUNCTION public.bb_s4_require_journal_source() FROM PUBLIC,anon,authenticated;
COMMIT;

-- Read-only verification (run separately):
-- SELECT tgname,tgenabled FROM pg_trigger
-- WHERE tgrelid='public.journal_entries'::regclass AND tgname='trg_bb_s4_required_source';
-- SELECT error_code,message,active FROM public.journal_error_messages WHERE error_code='JRN012';
