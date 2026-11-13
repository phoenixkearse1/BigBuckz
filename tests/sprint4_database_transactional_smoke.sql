-- DANGEROUS ONLY IF YOU REMOVE ROLLBACK: this inserts test rows temporarily.
-- Run on a disposable restored database or non-production Supabase development database.
-- Requires a preexisting ACTIVE ACCOUNTANT and distinct ACTIVE MANAGER.
-- All DML is rolled back when this script finishes successfully.
BEGIN;
SET LOCAL statement_timeout='60s';
DO $$
DECLARE v_accountant bigint; v_manager bigint;
        v_expense bigint; v_payable bigint; v_journal bigint;
        v_revenue_before numeric; v_revenue_after numeric;
        v_expenses_before numeric; v_expenses_after numeric;
        v_ledger_count integer; v_failed boolean := false;
BEGIN
 SELECT u.id INTO v_accountant FROM public.users u JOIN public.roles r ON u.role_id=r.id
 WHERE r.name='ACCOUNTANT' AND u.account_status='ACTIVE' ORDER BY u.id LIMIT 1;
 SELECT u.id INTO v_manager FROM public.users u JOIN public.roles r ON u.role_id=r.id
 WHERE r.name='MANAGER' AND u.account_status='ACTIVE' AND u.id IS DISTINCT FROM v_accountant
 ORDER BY u.id LIMIT 1;
 SELECT a.id INTO v_expense FROM public.accounts a JOIN public.account_categories c ON c.id=a.category_id
 WHERE c.category_name='Expense' AND a.active AND a.normal_side='DEBIT'
 ORDER BY CASE WHEN a.account_name='Salaries Expense' THEN 0 ELSE 1 END,a.id LIMIT 1;
 SELECT a.id INTO v_payable FROM public.accounts a JOIN public.account_categories c ON c.id=a.category_id
 WHERE c.category_name='Liability' AND a.active AND a.normal_side='CREDIT'
 ORDER BY CASE WHEN a.account_name='Salaries Payable' THEN 0 ELSE 1 END,a.id LIMIT 1;
 IF v_accountant IS NULL OR v_manager IS NULL OR v_expense IS NULL OR v_payable IS NULL THEN
   RAISE EXCEPTION 'S4 smoke requires active Accountant, Manager, Expense and Liability accounts';
 END IF;
 SELECT period_revenue,period_expenses INTO v_revenue_before,v_expenses_before
   FROM public.bb_s4_retained_earnings(CURRENT_DATE,CURRENT_DATE);
 INSERT INTO public.journal_entries(entry_date,description,created_by_user_id,entry_kind)
 VALUES (CURRENT_DATE,'S4 temporary accrued-expense smoke (ROLLBACK)',v_accountant,'ADJUSTING')
 RETURNING id INTO v_journal;
 INSERT INTO public.journal_entry_lines(journal_entry_id,line_number,account_id,side,amount)
 VALUES(v_journal,1,v_expense,'DEBIT',25.00),
       (v_journal,2,v_payable,'CREDIT',25.00);
 UPDATE public.journal_entries SET status='PENDING' WHERE id=v_journal;
 IF (SELECT COUNT(*) FROM public.ledger_entries WHERE journal_entry_id=v_journal)<>0 THEN
   RAISE EXCEPTION 'Adjustments posted before approval';
 END IF;
 BEGIN
   UPDATE public.journal_entries SET entry_kind='STANDARD' WHERE id=v_journal;
 EXCEPTION WHEN OTHERS THEN v_failed:=true; END;
 IF NOT v_failed THEN RAISE EXCEPTION 'Submitted adjustment kind was mutable'; END IF;
 UPDATE public.journal_entries SET status='APPROVED',reviewed_by_user_id=v_manager WHERE id=v_journal;
 SELECT COUNT(*) INTO v_ledger_count FROM public.ledger_entries WHERE journal_entry_id=v_journal;
 IF v_ledger_count<>2 THEN RAISE EXCEPTION 'Expected two adjustment ledger postings, got %',v_ledger_count; END IF;
 SELECT period_revenue,period_expenses INTO v_revenue_after,v_expenses_after
  FROM public.bb_s4_retained_earnings(CURRENT_DATE,CURRENT_DATE);
 IF v_expenses_after-v_expenses_before<>25 OR v_revenue_before<>v_revenue_after THEN
   RAISE EXCEPTION 'Adjustment changed incorrect Income Statement balances';
 END IF;
 IF (SELECT COUNT(*) FROM public.v_bb_s4_adjusting_journals WHERE journal_entry_id=v_journal)<>1 THEN
   RAISE EXCEPTION 'Adjustment missing from S4 register';
 END IF;
 RAISE NOTICE 'PASS: adjusting entry submits, blocks early posting/kind change, approves and posts exactly twice, updates net income';
END $$;
ROLLBACK;
