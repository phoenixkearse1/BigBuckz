-- Database-only CI tests: execute after migration (twice) on pristine fixture.
DO $$ DECLARE x record; v_count int;
BEGIN
 SELECT * INTO x FROM public.bb_s4_financial_summary(DATE '2010-04-01',DATE '2010-04-30');
 IF x.trial_debits <> 120 OR x.trial_credits <> 120 OR x.trial_difference <> 0 THEN
   RAISE EXCEPTION 'Trial balance should reconcile to 120/120; got %/%',x.trial_debits,x.trial_credits;
 END IF;
 IF x.revenue <> 100 OR x.expenses <> 20 OR x.net_income <> 80 THEN
   RAISE EXCEPTION 'Income Statement should be 100-20=80; got %, %, %',x.revenue,x.expenses,x.net_income;
 END IF;
 IF x.assets <> 100 OR x.liabilities <> 20 OR x.equity <> 80 OR x.balance_sheet_difference <> 0 THEN
   RAISE EXCEPTION 'Balance Sheet should be 100=20+80; got %,%,%',x.assets,x.liabilities,x.equity;
 END IF;
 IF x.ending_retained_earnings <> 80 OR x.beginning_retained_earnings <> 0 THEN
   RAISE EXCEPTION 'Retained earnings expected 80';
 END IF;
 IF x.is_trial_balanced IS NOT TRUE OR x.is_balance_sheet_balanced IS NOT TRUE THEN
   RAISE EXCEPTION 'Reports should be balanced';
 END IF;
 IF (SELECT COUNT(*) FROM public.v_bb_s4_posting_audit
     WHERE status='PENDING' AND ledger_row_count<>0)<>0 THEN
   RAISE EXCEPTION 'Pending adjustment must not post';
 END IF;
 INSERT INTO public.journal_entries(id,entry_date,description,status,created_by_user_id,entry_kind)
 VALUES(4,DATE '2010-04-30','CI adjustment (not posted)','PENDING',1,'ADJUSTING');
 IF (SELECT COUNT(*) FROM public.v_bb_s4_adjusting_journals)<>1 THEN
   RAISE EXCEPTION 'Adjusting register should contain one journal';
 END IF;
 IF (SELECT COUNT(*) FROM public.bb_s4_trial_balance(DATE '2010-04-30'))<>8 THEN
   RAISE EXCEPTION 'Trial balance should contain every account';
 END IF;
 SELECT COUNT(*) INTO v_count FROM public.journal_error_messages WHERE error_code LIKE 'S4%';
 IF v_count<8 THEN RAISE EXCEPTION 'Error catalog seeded incompletely'; END IF;
 RAISE NOTICE 'PASS: S4 migration, idempotency, all 4 reports, pending exclusion, adjustment register, catalog';
END $$;
