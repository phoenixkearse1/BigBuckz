-- Big Buckz: enable owner-authorized DRAFT deletion via the backend.
-- Run this once in Supabase SQL Editor before deploying the API Delete Draft button.
-- The service deletes draft lines first; existing FK RESTRICT rules still prevent
-- accidental removal of journals with attachments, notifications, or ledger postings.
-- All journal header/line DELETE operations continue to be audited by bb_s3_audit().
CREATE OR REPLACE FUNCTION public.bb_s3_guard_journal_header()
RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE v_role TEXT; v_status TEXT;
BEGIN
 IF TG_OP='DELETE' THEN
   IF OLD.status <> 'DRAFT' OR OLD.posted_at IS NOT NULL THEN
     RAISE EXCEPTION 'JRN008: Only unposted DRAFT journal headers can be deleted';
   END IF;
   RETURN OLD;
 END IF;
 IF TG_OP='INSERT' THEN
   IF NEW.status <> 'DRAFT' THEN RAISE EXCEPTION 'New journals must start as DRAFT'; END IF;
   NEW.created_at := now(); NEW.updated_at := now();
   RETURN NEW;
 END IF;
 IF NEW.id IS DISTINCT FROM OLD.id OR
    NEW.created_by_user_id IS DISTINCT FROM OLD.created_by_user_id THEN
   RAISE EXCEPTION 'Journal identity and creator cannot be changed';
 END IF;
 IF OLD.status='APPROVED' THEN RAISE EXCEPTION 'Approved journal entries are immutable'; END IF;
 IF OLD.status IN ('PENDING') AND
   (NEW.entry_date IS DISTINCT FROM OLD.entry_date OR NEW.description IS DISTINCT FROM OLD.description) THEN
   RAISE EXCEPTION 'Cannot change submitted journal details';
 END IF;
 IF OLD.status='DRAFT' AND NEW.status NOT IN ('DRAFT','PENDING') THEN
   RAISE EXCEPTION 'Draft journals must first be submitted';
 ELSIF OLD.status='PENDING' AND NEW.status NOT IN ('PENDING','APPROVED','REJECTED') THEN
   RAISE EXCEPTION 'JRN006: Pending journal may only be approved or rejected';
 ELSIF OLD.status='REJECTED' AND NEW.status NOT IN ('REJECTED','PENDING') THEN
   RAISE EXCEPTION 'Rejected journal may only be revised and resubmitted';
 END IF;
 IF NEW.status='PENDING' AND OLD.status <> 'PENDING' THEN
   PERFORM public.bb_s3_validate_journal(NEW.id);
   NEW.submitted_at := now();
   NEW.reviewed_by_user_id := NULL; NEW.reviewed_at := NULL;
   NEW.rejection_comment := NULL;
 ELSIF NEW.status IN ('APPROVED','REJECTED') AND OLD.status <> NEW.status THEN
   IF OLD.status <> 'PENDING' THEN RAISE EXCEPTION 'JRN006: Only pending journals can be reviewed'; END IF;
   IF NEW.reviewed_by_user_id IS NULL THEN RAISE EXCEPTION 'Reviewer is required'; END IF;
   SELECT r.name, u.account_status INTO v_role,v_status
     FROM public.users u JOIN public.roles r ON r.id=u.role_id
     WHERE u.id=NEW.reviewed_by_user_id;
   IF v_role IS DISTINCT FROM 'MANAGER' OR v_status IS DISTINCT FROM 'ACTIVE' THEN
     RAISE EXCEPTION 'JRN010: Reviewer must be an active manager';
   END IF;
   IF NEW.status='REJECTED' AND NULLIF(btrim(NEW.rejection_comment),'') IS NULL THEN
     RAISE EXCEPTION 'JRN005: Rejection comment required';
   END IF;
   PERFORM public.bb_s3_validate_journal(NEW.id);
   NEW.reviewed_at := now();
   IF NEW.status='APPROVED' THEN NEW.posted_at := now(); END IF;
 END IF;
 NEW.updated_at := now();
 RETURN NEW;
END $$;
