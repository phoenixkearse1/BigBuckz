-- Sprint 4 GO/NO-GO checks. Read-only. Raise if posting integrity broken;
-- do NOT raise for opening-balance imbalance (it requires an accounting decision).
DO $$ DECLARE v_problem bigint;
BEGIN
 IF NOT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema='public'
   AND table_name='journal_entries' AND column_name='entry_kind') THEN
   RAISE EXCEPTION 'S4 migration not installed';
 END IF;
 SELECT COUNT(*) INTO v_problem FROM public.v_bb_s4_posting_audit
 WHERE (status='APPROVED' AND (journal_line_count<>posted_line_count OR journal_line_count<>ledger_row_count))
    OR (status<>'APPROVED' AND ledger_row_count>0);
 IF v_problem>0 THEN RAISE EXCEPTION 'Existing posted journal integrity violations: %',v_problem; END IF;
 SELECT COUNT(*) INTO v_problem FROM public.ledger_entries l
 JOIN public.journal_entries j ON j.id=l.journal_entry_id
 WHERE j.status<>'APPROVED';
 IF v_problem>0 THEN RAISE EXCEPTION 'Unapproved ledger entries: %',v_problem; END IF;
 RAISE NOTICE 'Sprint 4 posting integrity checks passed';
END $$;
SELECT 'Opening-account balance diagnostic' AS check_name,
       COALESCE(SUM(CASE WHEN normal_side='DEBIT' THEN initial_balance
                         ELSE -initial_balance END),0)::numeric(20,2) AS debit_minus_credit_opening
FROM public.accounts;
SELECT * FROM public.bb_s4_financial_summary(DATE '2010-04-01',DATE '2010-04-30');
