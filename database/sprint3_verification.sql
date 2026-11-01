-- BigBuckz Sprint 3: verification for LIVE side/amount journal schema.
-- Run only AFTER corrected migration succeeds. Tests are rolled back.
SELECT table_name FROM information_schema.tables
WHERE table_schema='public' AND table_name IN
 ('journal_entries','journal_entry_lines','journal_source_documents','ledger_entries',
  'journal_event_log','journal_error_messages','journal_notification_outbox')
ORDER BY table_name;

SELECT routine_name FROM information_schema.routines
WHERE routine_schema='public' AND routine_name LIKE 'bb_s3_%' ORDER BY routine_name;

SELECT status,COUNT(*) FROM public.journal_entries GROUP BY status ORDER BY status;
SELECT * FROM public.v_bb_s3_journal_totals ORDER BY journal_entry_id DESC LIMIT 10;

-- This test requires at least 1 ACTIVE MANAGER user and 2 active accounts.
-- The DO block prints a PASS notice and the enclosing transaction rolls back.
BEGIN;
DO $$
DECLARE v_creator BIGINT; v_manager BIGINT; v_debit BIGINT; v_credit BIGINT;
        v_journal BIGINT; v_n INT;
BEGIN
 SELECT id INTO v_creator FROM public.users WHERE account_status='ACTIVE' ORDER BY id LIMIT 1;
 SELECT u.id INTO v_manager FROM public.users u
 JOIN public.roles r ON r.id=u.role_id
 WHERE r.name='MANAGER' AND u.account_status='ACTIVE' ORDER BY u.id LIMIT 1;
 SELECT id INTO v_debit FROM public.accounts WHERE active=true AND normal_side='DEBIT' ORDER BY id LIMIT 1;
 SELECT id INTO v_credit FROM public.accounts WHERE active=true AND normal_side='CREDIT' ORDER BY id LIMIT 1;
 IF v_creator IS NULL OR v_manager IS NULL OR v_debit IS NULL OR v_credit IS NULL THEN
   RAISE EXCEPTION 'Need an ACTIVE user, ACTIVE MANAGER, active debit-normal account and active credit-normal account';
 END IF;
 INSERT INTO public.journal_entries(entry_date,description,created_by_user_id)
 VALUES (current_date,'Sprint 3 rollback-only verification',v_creator)
 RETURNING id INTO v_journal;
 INSERT INTO public.journal_entry_lines(journal_entry_id,line_number,account_id,side,amount)
 VALUES (v_journal,1,v_debit,'DEBIT',125.00),
        (v_journal,2,v_credit,'CREDIT',125.00);
 UPDATE public.journal_entries SET status='PENDING' WHERE id=v_journal;
 IF NOT EXISTS(SELECT 1 FROM public.v_bb_s3_pending_journals
               WHERE journal_entry_id=v_journal AND is_balanced) THEN
   RAISE EXCEPTION 'FAIL: journal was not pending/balanced';
 END IF;
 UPDATE public.journal_entries SET status='APPROVED',reviewed_by_user_id=v_manager
 WHERE id=v_journal;
 SELECT COUNT(*) INTO v_n FROM public.ledger_entries WHERE journal_entry_id=v_journal;
 IF v_n<>2 THEN RAISE EXCEPTION 'FAIL: expected 2 ledger rows, found %',v_n; END IF;
 IF NOT EXISTS(SELECT 1 FROM public.journal_entries WHERE id=v_journal AND posted_at IS NOT NULL) THEN
   RAISE EXCEPTION 'FAIL: posted_at not populated';
 END IF;
 RAISE NOTICE 'PASS: journal %, approved by manager %, with 2 postings. Rolling back test data.',v_journal,v_manager;
END $$;
ROLLBACK;
