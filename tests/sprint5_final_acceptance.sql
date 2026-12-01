-- Runs only against the disposable closing fixture; transactions roll back.
BEGIN;
DO $$
DECLARE actor bigint; manager_id bigint; admin_id bigint; j bigint; payload jsonb; n bigint;
BEGIN
 SELECT id INTO actor FROM users WHERE username='aaccountant0926';
 SELECT id INTO manager_id FROM users WHERE username='mmanager0926';
 INSERT INTO roles(name) VALUES ('ADMIN') RETURNING id INTO n;
 INSERT INTO users(username,first_name,last_name,email,password_hash,role_id) VALUES ('fixture_admin','Fixture','Admin','admin@example.invalid','not-a-login',n) RETURNING id INTO admin_id;
 FOREACH n IN ARRAY ARRAY[actor,manager_id,admin_id] LOOP
 SELECT public.bb_s5_dashboard_summary(n,NULL,NULL) INTO payload;
 IF jsonb_array_length(payload->'ratios')<>26 OR payload->>'report_from'<>'2010-04-01' OR payload->>'report_to'<>'2010-04-30' THEN RAISE EXCEPTION 'Role dashboard/default period failed'; END IF;
 END LOOP;
 BEGIN
 PERFORM public.bb_s5_dashboard_summary(-1,NULL,NULL);
 RAISE EXCEPTION 'Unknown user was allowed';
 EXCEPTION WHEN insufficient_privilege THEN NULL;
 END;
 INSERT INTO journal_entries(entry_date,description,created_by_user_id) VALUES ('2010-04-30','Acceptance draft',actor) RETURNING id INTO j;
 INSERT INTO journal_entry_lines(journal_entry_id,line_number,account_id,side,amount) SELECT j,1,id,'DEBIT',100 FROM accounts WHERE account_number=1000000000;
 INSERT INTO journal_entry_lines(journal_entry_id,line_number,account_id,side,amount) SELECT j,2,id,'CREDIT',100 FROM accounts WHERE account_number=4000000000;
 INSERT INTO journal_source_documents(journal_entry_id,original_filename,mime_type,storage_object_path,file_size_bytes,uploaded_by_user_id) VALUES(j,'fixture.pdf','application/pdf','acceptance-'||j,1,actor);
 UPDATE journal_entries SET status='PENDING' WHERE id=j;
 IF NOT EXISTS(SELECT 1 FROM public.bb_s5_dashboard_messages(manager_id) WHERE message_code='PENDING_JOURNALS') OR NOT EXISTS(SELECT 1 FROM public.bb_s5_dashboard_messages(actor) WHERE message_code='MY_PENDING_JOURNALS') THEN RAISE EXCEPTION 'Missing pending message'; END IF;
 IF EXISTS(SELECT 1 FROM public.bb_s5_dashboard_messages(actor) WHERE message_code='PENDING_JOURNALS') THEN RAISE EXCEPTION 'Manager message leaked'; END IF;
 IF (SELECT net_income FROM public.bb_s5_financial_metrics('2010-04-01','2010-04-30'))<>4525 THEN RAISE EXCEPTION 'Pending journal affected ratios'; END IF;
 UPDATE journal_entries SET status='REJECTED',reviewed_by_user_id=manager_id,rejection_comment='Fixture rejection' WHERE id=j;
 IF NOT EXISTS(SELECT 1 FROM public.bb_s5_dashboard_messages(actor) WHERE message_code='MY_REJECTED_JOURNALS') THEN RAISE EXCEPTION 'Missing rejection message'; END IF;
 IF (SELECT net_income FROM public.bb_s5_financial_metrics('2010-04-01','2010-04-30'))<>4525 THEN RAISE EXCEPTION 'Rejected journal affected ratios'; END IF;
 UPDATE journal_entries SET status='PENDING' WHERE id=j;
 UPDATE journal_entries SET status='APPROVED',reviewed_by_user_id=manager_id WHERE id=j;
 IF (SELECT net_income FROM public.bb_s5_financial_metrics('2010-04-01','2010-04-30'))<>4625 THEN RAISE EXCEPTION 'Approved journal did not update income'; END IF;
 IF EXISTS(SELECT 1 FROM public.bb_s5_calculate_ratios('2000-01-01','2000-01-31') WHERE value IS NOT NULL) THEN RAISE EXCEPTION 'Empty period returned a ratio'; END IF;
END $$;
ROLLBACK;
