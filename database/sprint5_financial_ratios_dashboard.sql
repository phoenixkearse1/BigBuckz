-- BigBuckz SWE 4713 | Sprint 5 | PostgreSQL / Supabase
-- Run the whole file in SQL Editor after a backup. No changes to existing accounting rows.
-- Based on the 2026-11-29 database inventory and Sprint 4 closing correction.
-- All ratios are raw decimal values (0.3371 = 33.71%); frontend formats using unit.
-- Thresholds are provisional classroom defaults, NOT researched industry standards.
BEGIN;
SET LOCAL lock_timeout = '5s';
SET LOCAL statement_timeout = '120s';
SET LOCAL search_path = public, pg_catalog;

-- 1. Verify prerequisites and the supplied baseline before any changes.
DO $$
DECLARE s record;
BEGIN
 IF to_regclass('public.bb_s4_closing_journals') IS NULL OR
    to_regprocedure('public.bb_s4_financial_summary(date,date)') IS NULL OR
    to_regprocedure('public.bb_s4_account_balances(date)') IS NULL OR
    to_regprocedure('public.bb_s4_income_statement(date,date)') IS NULL THEN
   RAISE EXCEPTION 'Sprint 4 reporting/closing prerequisites missing';
 END IF;
 SELECT * INTO STRICT s FROM public.bb_s4_financial_summary(DATE '2010-04-01',DATE '2010-04-30');
 IF ROW(s.revenue,s.expenses,s.net_income,s.assets,s.liabilities,s.equity,s.trial_debits,s.trial_credits)
    IS DISTINCT FROM ROW(13425::numeric,8900::numeric,4525::numeric,26795::numeric,2020::numeric,24775::numeric,36195::numeric,36195::numeric)
    OR s.is_trial_balanced IS DISTINCT FROM true OR s.is_balance_sheet_balanced IS DISTINCT FROM true THEN
   RAISE EXCEPTION 'April 2010 baseline changed; investigate before Sprint 5 migration';
 END IF;
END $$;

-- 2. Metadata only: independent of the existing chart of accounts.
CREATE TABLE IF NOT EXISTS public.bb_s5_ratio_definitions (
 ratio_code text PRIMARY KEY,
 ratio_name text NOT NULL,
 category text NOT NULL CHECK(category IN ('PROFITABILITY','LIQUIDITY','LEVERAGE','ACTIVITY','OTHER')),
 formula text NOT NULL,
 unit text NOT NULL CHECK(unit IN ('PERCENT','MULTIPLE','DAYS','CURRENCY')),
 description text NOT NULL,
 display_order integer NOT NULL UNIQUE
);
CREATE TABLE IF NOT EXISTS public.bb_s5_ratio_thresholds (
 ratio_code text PRIMARY KEY REFERENCES public.bb_s5_ratio_definitions(ratio_code),
 direction text NOT NULL CHECK(direction IN ('HIGHER','LOWER')),
 green_boundary numeric NOT NULL,
 yellow_boundary numeric NOT NULL,
 period_basis text NOT NULL CHECK(period_basis IN ('ANY','CALENDAR_MONTH')),
 provisional boolean NOT NULL DEFAULT true,
 benchmark_source text NOT NULL,
 CHECK((direction='HIGHER' AND green_boundary>yellow_boundary) OR
       (direction='LOWER' AND green_boundary<yellow_boundary))
);
CREATE TABLE IF NOT EXISTS public.bb_s5_account_classifications (
 account_id bigint PRIMARY KEY REFERENCES public.accounts(id) ON DELETE RESTRICT,
 metric_group text NOT NULL CHECK(metric_group IN (
 'CASH','MARKETABLE_SECURITIES','RECEIVABLE','OTHER_CURRENT_ASSET','INVENTORY','FIXED_ASSET',
 'OTHER_NONCURRENT_ASSET','BORROWING','OTHER_LIABILITY','SALES','NONOPERATING_REVENUE',
 'OPERATING_EXPENSE','COGS','INTEREST_EXPENSE','TAX_EXPENSE','OTHER_NONOPERATING_EXPENSE'))
);
-- Use exact account numbers from the inventory, not fuzzy account-name searches.
-- New specialized accounts must be classified before their ratios are considered reliable.
INSERT INTO public.bb_s5_account_classifications(account_id,metric_group)
SELECT a.id,v.metric_group FROM public.accounts a JOIN (VALUES
 (1000000000::bigint,'CASH'),(1010000000,'MARKETABLE_SECURITIES'),(1030000000,'RECEIVABLE'),
 (1040000000,'OTHER_CURRENT_ASSET'),(1100000000,'INVENTORY'),(1150000000,'OTHER_CURRENT_ASSET'),
 (1160000000,'OTHER_CURRENT_ASSET'),(1200000000,'OTHER_CURRENT_ASSET'),(1210000000,'OTHER_CURRENT_ASSET'),
 (1500000000,'FIXED_ASSET'),(1600000000,'FIXED_ASSET'),(1650000000,'FIXED_ASSET'),
 (1700000000,'FIXED_ASSET'),(1710000000,'FIXED_ASSET'),(1720000000,'FIXED_ASSET'),
 (2000000000,'OTHER_LIABILITY'),(2010000000,'BORROWING'),(2020000000,'OTHER_LIABILITY'),
 (2050000000,'BORROWING'),(2100000000,'OTHER_LIABILITY'),(2150000000,'OTHER_LIABILITY'),(2200000000,'OTHER_LIABILITY'),
 (4000000000,'SALES'),(4050000000,'SALES'),(4100000000,'NONOPERATING_REVENUE'),
 (5010000000,'OPERATING_EXPENSE'),(5020000000,'OPERATING_EXPENSE'),(5060000000,'OPERATING_EXPENSE'),
 (5070000000,'OPERATING_EXPENSE'),(5080000000,'OPERATING_EXPENSE'),(5090000000,'OPERATING_EXPENSE'),
 (5110000000,'OPERATING_EXPENSE'),(5120000000,'OPERATING_EXPENSE'),(5150000000,'OPERATING_EXPENSE'),
 (5180000000,'OPERATING_EXPENSE'),(5200000000,'OPERATING_EXPENSE'),(5250000000,'OPERATING_EXPENSE')
) v(account_number,metric_group) ON a.account_number=v.account_number
ON CONFLICT(account_id) DO NOTHING;

INSERT INTO public.bb_s5_ratio_definitions VALUES
 ('GROSS_MARGIN','Gross profit margin','PROFITABILITY','(Sales - COGS) / Sales','PERCENT','Requires separately classified cost of goods sold.',10),
 ('OPERATING_MARGIN','Operating profit margin','PROFITABILITY','(Sales - COGS - operating expenses) / Sales','PERCENT','Excludes non-operating income, interest and tax expense.',20),
 ('NET_MARGIN','Net profit margin','PROFITABILITY','Net income / Sales','PERCENT','Net income from recorded books; no unrecorded taxes estimated.',30),
 ('ROA','Return on assets','PROFITABILITY','Net income / Ending assets','PERCENT','Period return using ending assets, per course handout.',40),
 ('ROE','Return on equity','PROFITABILITY','Net income / Ending equity','PERCENT','Period return using ending total equity.',50),
 ('COMMON_ROE','Return on common equity','PROFITABILITY','(Net income - preferred dividends) / (Equity - preferred stock)','PERCENT','Requires preferred stock and dividend data.',60),
 ('EPS','Earnings per share','PROFITABILITY','(Net income - preferred dividends) / Common shares','CURRENCY','Requires common shares outstanding and preferred dividends.',70),
 ('CURRENT_RATIO','Current ratio','LIQUIDITY','Current assets / Current liabilities','MULTIPLE','Short-term ability to meet liabilities.',80),
 ('QUICK_RATIO','Quick ratio (course formula)','LIQUIDITY','(Current assets - inventory) / Current liabilities','MULTIPLE','Course handout formula; unlike stricter acid-test, includes other current assets.',90),
 ('INVENTORY_NWC','Inventory to net working capital','LIQUIDITY','Inventory / (Current assets - current liabilities)','PERCENT','Share of positive working capital tied up in inventory.',100),
 ('DEBT_ASSETS','Debt-to-assets','LEVERAGE','Recorded borrowings / Total assets','PERCENT','Debt means mapped borrowing accounts, not all liabilities.',110),
 ('DEBT_EQUITY','Debt-to-equity','LEVERAGE','Recorded borrowings / Total equity','MULTIPLE','Debt means mapped borrowing accounts, not all liabilities.',120),
 ('LONG_DEBT_EQUITY','Long-term debt-to-equity','LEVERAGE','Long-term borrowings / Total equity','MULTIPLE','Borrowings classified as long-term liabilities.',130),
 ('INTEREST_COVERAGE','Times interest earned','LEVERAGE','EBIT / Interest expense','MULTIPLE','Requires recorded interest expense and complete operating classification.',140),
 ('FIXED_CHARGE_COVERAGE','Fixed-charge coverage','LEVERAGE','(EBIT + lease obligations) / (Interest + lease obligations)','MULTIPLE','Requires separately recorded lease obligations.',150),
 ('INVENTORY_TURNOVER','Inventory turnover','ACTIVITY','Sales / Ending inventory','MULTIPLE','Course formula, not the alternative COGS / average inventory formula.',160),
 ('FIXED_ASSET_TURNOVER','Fixed assets turnover','ACTIVITY','Sales / Ending net fixed assets','MULTIPLE','Period sales divided by net fixed assets, including contra-assets.',170),
 ('ASSET_TURNOVER','Total assets turnover','ACTIVITY','Sales / Ending assets','MULTIPLE','Period sales divided by ending assets.',180),
 ('AR_TURNOVER','Accounts receivable turnover','ACTIVITY','Annual credit sales / Accounts receivable','MULTIPLE','Requires separately identified credit sales.',190),
 ('COLLECTION_PERIOD','Average collection period','ACTIVITY','Accounts receivable / (Annual sales / 365)','DAYS','Course formula requires a full year of sales; no annualization assumption.',200),
 ('DIVIDEND_YIELD','Dividend yield','OTHER','Annual dividends per share / Market price per share','PERCENT','Requires share and market data.',210),
 ('PRICE_EARNINGS','Price-earnings ratio','OTHER','Market price per share / EPS','MULTIPLE','Requires share and market data.',220),
 ('DIVIDEND_PAYOUT','Dividend payout','OTHER','Dividends per share / Earnings per share','PERCENT','Requires common-share and preferred-dividend data.',230),
 ('CASH_FLOW_PER_SHARE','Cash flow per share','OTHER','(Net income + depreciation) / Common shares','CURRENCY','Requires shares outstanding.',240),
 ('LIABILITIES_ASSETS','Liabilities-to-assets','LEVERAGE','Total liabilities / Total assets','PERCENT','Separately shows all creditor obligations, including payables and unearned revenue.',250),
 ('LIABILITIES_EQUITY','Liabilities-to-equity','LEVERAGE','Total liabilities / Total equity','MULTIPLE','Broad leverage measure, distinct from borrowing-only debt.',260)
ON CONFLICT(ratio_code) DO NOTHING;

-- Provisional thresholds. Exact boundary is inclusive for GREEN, then YELLOW.
-- Monthly-only return/turnover bands are intentionally not applied to arbitrary date ranges.
INSERT INTO public.bb_s5_ratio_thresholds VALUES
 ('CURRENT_RATIO','HIGHER',2,1,'ANY',true,'Illustrative classroom defaults; pending benchmark research'),
 ('QUICK_RATIO','HIGHER',1,0.75,'ANY',true,'Illustrative classroom defaults; course formula'),
 ('NET_MARGIN','HIGHER',0.10,0.05,'ANY',true,'Illustrative classroom defaults; industry dependent'),
 ('OPERATING_MARGIN','HIGHER',0.15,0.05,'ANY',true,'Illustrative classroom defaults; industry dependent'),
 ('GROSS_MARGIN','HIGHER',0.40,0.20,'ANY',true,'Illustrative classroom defaults; industry dependent'),
 ('ROA','HIGHER',0.01,0.005,'CALENDAR_MONTH',true,'Illustrative monthly defaults; not annual benchmarks'),
 ('ROE','HIGHER',0.015,0.005,'CALENDAR_MONTH',true,'Illustrative monthly defaults; not annual benchmarks'),
 ('INVENTORY_NWC','LOWER',0.25,0.50,'ANY',true,'Illustrative classroom defaults; industry dependent'),
 ('DEBT_ASSETS','LOWER',0.40,0.60,'ANY',true,'Illustrative classroom defaults; industry dependent'),
 ('DEBT_EQUITY','LOWER',0.50,1.00,'ANY',true,'Illustrative classroom defaults; industry dependent'),
 ('LONG_DEBT_EQUITY','LOWER',0.50,1.00,'ANY',true,'Illustrative classroom defaults; industry dependent'),
 ('INTEREST_COVERAGE','HIGHER',3,1.5,'ANY',true,'Illustrative classroom defaults; industry dependent'),
 ('ASSET_TURNOVER','HIGHER',0.10,0.05,'CALENDAR_MONTH',true,'Illustrative monthly defaults; not annual benchmarks'),
 ('FIXED_ASSET_TURNOVER','HIGHER',0.20,0.10,'CALENDAR_MONTH',true,'Illustrative monthly defaults; not annual benchmarks'),
 ('INVENTORY_TURNOVER','HIGHER',0.50,0.25,'CALENDAR_MONTH',true,'Illustrative monthly defaults; not annual benchmarks'),
 ('LIABILITIES_ASSETS','LOWER',0.40,0.60,'ANY',true,'Illustrative classroom defaults; industry dependent'),
 ('LIABILITIES_EQUITY','LOWER',0.50,1.00,'ANY',true,'Illustrative classroom defaults; industry dependent')
ON CONFLICT(ratio_code) DO NOTHING;

-- 3. Latest approved/posted date. If empty, use current month and mark no posted data.
CREATE OR REPLACE FUNCTION public.bb_s5_latest_reporting_period()
RETURNS TABLE(report_from date,report_to date,has_posted_data boolean)
LANGUAGE sql STABLE SECURITY INVOKER SET search_path=pg_catalog,public AS $$
 SELECT date_trunc('month',COALESCE(x.last_date,CURRENT_DATE)::timestamp)::date,
        COALESCE(x.last_date,CURRENT_DATE),x.last_date IS NOT NULL
 FROM (SELECT max(l.transaction_date) last_date FROM public.ledger_entries l
       JOIN public.journal_entries j ON j.id=l.journal_entry_id AND j.status='APPROVED') x;
$$;

-- 4. Financial metrics reuse Sprint 4's closing-aware period functions.
CREATE OR REPLACE FUNCTION public.bb_s5_financial_metrics(p_from date,p_to date)
RETURNS TABLE(report_from date,report_to date,has_posted_data boolean,has_period_activity boolean,
 is_balanced boolean,revenue numeric,expenses numeric,net_income numeric,assets numeric,
 liabilities numeric,equity numeric,current_assets numeric,current_liabilities numeric,
 inventory numeric,fixed_assets numeric,borrowings numeric,long_term_borrowings numeric,
 receivables numeric,cash numeric,sales numeric,cogs numeric,operating_income numeric,
 ebit numeric,interest_expense numeric,unclassified_current_assets bigint,
 unclassified_fixed_assets bigint,unclassified_liabilities bigint,unclassified_income bigint)
LANGUAGE plpgsql STABLE SECURITY INVOKER SET search_path=pg_catalog,public AS $$
BEGIN
 PERFORM public.bb_s4_validate_period(p_from,p_to);
 RETURN QUERY
 WITH b AS (
   SELECT x.*,sc.subcategory_name,m.metric_group
   FROM public.bb_s4_account_balances(p_to) x
   JOIN public.accounts a ON a.id=x.account_id
   JOIN public.account_subcategories sc ON sc.id=a.subcategory_id AND sc.category_id=a.category_id
   LEFT JOIN public.bb_s5_account_classifications m ON m.account_id=a.id
 ), bal AS (
   SELECT COALESCE(sum(debit_positive_balance) FILTER(WHERE category='Asset' AND subcategory_name='Current Assets'),0) ca,
     COALESCE(-sum(debit_positive_balance) FILTER(WHERE category='Liability' AND subcategory_name='Current Liabilities'),0) cl,
     COALESCE(sum(debit_positive_balance) FILTER(WHERE category='Asset' AND metric_group='INVENTORY'),0) inv,
     COALESCE(sum(debit_positive_balance) FILTER(WHERE category='Asset' AND metric_group='FIXED_ASSET'),0) fixed,
     COALESCE(-sum(debit_positive_balance) FILTER(WHERE category='Liability' AND metric_group='BORROWING'),0) debt,
     COALESCE(-sum(debit_positive_balance) FILTER(WHERE category='Liability' AND metric_group='BORROWING' AND subcategory_name='Long-Term Liabilities'),0) ltdebt,
     COALESCE(sum(debit_positive_balance) FILTER(WHERE category='Asset' AND metric_group='RECEIVABLE'),0) ar,
     COALESCE(sum(debit_positive_balance) FILTER(WHERE category='Asset' AND metric_group='CASH'),0) cash_value,
     count(*) FILTER(WHERE category='Asset' AND subcategory_name='Current Assets' AND metric_group IS NULL AND debit_positive_balance<>0) unknown_ca,
     count(*) FILTER(WHERE category='Asset' AND subcategory_name<>'Current Assets' AND metric_group IS NULL AND debit_positive_balance<>0) unknown_fixed,
     count(*) FILTER(WHERE category='Liability' AND metric_group IS NULL AND debit_positive_balance<>0) unknown_debt
   FROM b
 ), inc AS (
   SELECT x.*,m.metric_group FROM public.bb_s4_income_statement(p_from,p_to) x
   LEFT JOIN public.bb_s5_account_classifications m ON m.account_id=x.account_id
 ), i AS (
   SELECT COALESCE(sum(period_amount) FILTER(WHERE category='Revenue' AND metric_group='SALES'),0) sales_value,
     COALESCE(sum(period_amount) FILTER(WHERE account_number=4050000000 AND category='Revenue'),0) merchandise_sales,
     sum(period_amount) FILTER(WHERE category='Expense' AND metric_group='COGS' AND EXISTS (
       SELECT 1 FROM public.ledger_entries l
       JOIN public.journal_entries j ON j.id=l.journal_entry_id
       WHERE l.account_id=inc.account_id AND j.status='APPROVED'
         AND l.transaction_date BETWEEN p_from AND p_to
         AND NOT EXISTS (SELECT 1 FROM public.bb_s4_closing_journals c WHERE c.journal_id=j.id)
     )) cogs_value,
     COALESCE(sum(period_amount) FILTER(WHERE category='Expense' AND metric_group='OPERATING_EXPENSE'),0) op_exp,
     sum(period_amount) FILTER(WHERE category='Expense' AND metric_group='INTEREST_EXPENSE') interest_value,
     COALESCE(sum(period_amount) FILTER(WHERE category='Expense' AND metric_group='TAX_EXPENSE'),0) tax_value,
     count(*) FILTER(WHERE period_amount<>0 AND (metric_group IS NULL OR
       (category='Revenue' AND metric_group NOT IN ('SALES','NONOPERATING_REVENUE')) OR
       (category='Expense' AND metric_group NOT IN ('OPERATING_EXPENSE','COGS','INTEREST_EXPENSE','TAX_EXPENSE','OTHER_NONOPERATING_EXPENSE')))) unknown_income
   FROM inc
 ), s AS (SELECT * FROM public.bb_s4_financial_summary(p_from,p_to)),
 activity AS (
   SELECT EXISTS(SELECT 1 FROM public.ledger_entries l JOIN public.journal_entries j ON j.id=l.journal_entry_id
     WHERE j.status='APPROVED' AND l.transaction_date<=p_to) any_data,
   EXISTS(SELECT 1 FROM public.ledger_entries l JOIN public.journal_entries j ON j.id=l.journal_entry_id
     WHERE j.status='APPROVED' AND l.transaction_date BETWEEN p_from AND p_to
     AND NOT EXISTS(SELECT 1 FROM public.bb_s4_closing_journals c WHERE c.journal_id=j.id)) period_data
 )
 SELECT p_from,p_to,activity.any_data,activity.period_data,
        s.is_trial_balanced AND s.is_balance_sheet_balanced,
        s.revenue,s.expenses,s.net_income,s.assets,s.liabilities,s.equity,
        bal.ca,bal.cl,bal.inv,bal.fixed,bal.debt,bal.ltdebt,bal.ar,bal.cash_value,
        i.sales_value,i.cogs_value,
        -- Service-only books have no recorded COGS; operating margin uses recorded operating costs.
        CASE WHEN i.unknown_income=0 AND (i.cogs_value IS NOT NULL OR i.merchandise_sales=0) THEN i.sales_value-COALESCE(i.cogs_value,0)-i.op_exp END,
        CASE WHEN i.unknown_income=0 THEN s.net_income+COALESCE(i.interest_value,0)+i.tax_value END,
        i.interest_value,bal.unknown_ca,bal.unknown_fixed,bal.unknown_debt,i.unknown_income
 FROM s CROSS JOIN bal CROSS JOIN i CROSS JOIN activity;
END $$;

-- 5. Health classification. N/A is distinct from a poor financial result.
CREATE OR REPLACE FUNCTION public.bb_s5_ratio_status(p_code text,p_value numeric,p_from date,p_to date)
RETURNS text LANGUAGE sql STABLE SECURITY INVOKER SET search_path=pg_catalog,public AS $$
 SELECT CASE WHEN p_value IS NULL THEN 'NOT_AVAILABLE'
             WHEN t.ratio_code IS NULL THEN 'UNRATED'
             WHEN t.period_basis='CALENDAR_MONTH' AND
              (p_from IS NULL OR p_to IS NULL OR p_from<>date_trunc('month',p_from::timestamp)::date OR
               p_to<>(date_trunc('month',p_from::timestamp)+interval '1 month - 1 day')::date) THEN 'UNRATED'
             WHEN t.direction='HIGHER' AND p_value>=t.green_boundary THEN 'GREEN'
             WHEN t.direction='HIGHER' AND p_value>=t.yellow_boundary THEN 'YELLOW'
             WHEN t.direction='LOWER' AND p_value<=t.green_boundary THEN 'GREEN'
             WHEN t.direction='LOWER' AND p_value<=t.yellow_boundary THEN 'YELLOW'
             ELSE 'RED' END
 FROM (SELECT 1) x LEFT JOIN public.bb_s5_ratio_thresholds t ON t.ratio_code=p_code;
$$;

-- 6. Calculate all handout ratios for which reliable inputs exist; catalog unavailable ones.
-- No divide-by-zero, negative denominators or invented share/market/credit-sales data.
CREATE OR REPLACE FUNCTION public.bb_s5_calculate_ratios(p_from date,p_to date)
RETURNS TABLE(ratio_code text,ratio_name text,category text,formula text,unit text,description text,
 numerator numeric,denominator numeric,value numeric,status text,unavailable_reason text,
 green_boundary numeric,yellow_boundary numeric,threshold_direction text,threshold_period_basis text,
 provisional boolean,benchmark_source text,display_order integer)
LANGUAGE sql STABLE SECURITY INVOKER SET search_path=pg_catalog,public AS $$
 WITH m AS (SELECT * FROM public.bb_s5_financial_metrics(p_from,p_to)),
 inputs AS (
 SELECT v.* FROM m CROSS JOIN LATERAL (VALUES
  ('GROSS_MARGIN',m.sales-m.cogs,m.sales,m.has_period_activity AND m.unclassified_income=0 AND m.cogs IS NOT NULL,'No separately recorded COGS or sales classification incomplete'),
  ('OPERATING_MARGIN',m.operating_income,m.sales,m.has_period_activity AND m.unclassified_income=0,'No period activity or incomplete income classification'),
  ('NET_MARGIN',m.net_income,m.sales,m.has_period_activity AND m.unclassified_income=0,'No period activity or incomplete sales classification'),
  ('ROA',m.net_income,m.assets,m.has_period_activity,'No period activity'),
  ('ROE',m.net_income,m.equity,m.has_period_activity,'No period activity'),
  ('CURRENT_RATIO',m.current_assets,m.current_liabilities,true,NULL),
  ('QUICK_RATIO',m.current_assets-m.inventory,m.current_liabilities,m.unclassified_current_assets=0,'Current-asset classification incomplete'),
  ('INVENTORY_NWC',m.inventory,m.current_assets-m.current_liabilities,m.unclassified_current_assets=0,'Current-asset classification incomplete'),
  ('DEBT_ASSETS',m.borrowings,m.assets,m.unclassified_liabilities=0,'Liability classification incomplete'),
  ('DEBT_EQUITY',m.borrowings,m.equity,m.unclassified_liabilities=0,'Liability classification incomplete'),
  ('LONG_DEBT_EQUITY',m.long_term_borrowings,m.equity,m.unclassified_liabilities=0,'Liability classification incomplete'),
  ('INTEREST_COVERAGE',m.ebit,m.interest_expense,m.has_period_activity AND m.unclassified_income=0 AND m.interest_expense IS NOT NULL,'No recorded interest expense or incomplete income classification'),
  ('INVENTORY_TURNOVER',m.sales,m.inventory,m.has_period_activity AND m.unclassified_income=0 AND m.unclassified_current_assets=0,'No period activity or incomplete sales/inventory classification'),
  ('FIXED_ASSET_TURNOVER',m.sales,m.fixed_assets,m.has_period_activity AND m.unclassified_income=0 AND m.unclassified_fixed_assets=0,'No period activity or incomplete sales/fixed-asset classification'),
  ('ASSET_TURNOVER',m.sales,m.assets,m.has_period_activity AND m.unclassified_income=0,'No period activity or incomplete sales classification'),
  ('COLLECTION_PERIOD',m.receivables,m.sales/365,m.has_period_activity AND m.unclassified_income=0 AND m.unclassified_current_assets=0 AND p_to=(p_from+interval '1 year - 1 day')::date,'Requires a full year of recorded sales and complete classifications'),
  ('LIABILITIES_ASSETS',m.liabilities,m.assets,true,NULL),
  ('LIABILITIES_EQUITY',m.liabilities,m.equity,true,NULL)
 ) v(code,num,den,available,reason)),
 result AS (
 SELECT d.*,i.num,i.den,
 CASE WHEN NOT m.has_posted_data THEN 'No approved postings as of report date'
      WHEN NOT m.is_balanced THEN 'Accounting statements do not reconcile'
      WHEN i.code IS NULL THEN d.description
      WHEN i.available IS DISTINCT FROM true THEN i.reason
      WHEN i.num IS NULL OR i.den IS NULL THEN 'Required input missing'
      WHEN i.den<=0 THEN 'Denominator is zero or negative'
      WHEN d.ratio_code IN ('CURRENT_RATIO','QUICK_RATIO','INVENTORY_NWC','DEBT_ASSETS','DEBT_EQUITY','LONG_DEBT_EQUITY','LIABILITIES_ASSETS','LIABILITIES_EQUITY','COLLECTION_PERIOD') AND i.num<0 THEN 'Negative asset, debt or liability numerator requires review'
      ELSE NULL END AS why
 FROM public.bb_s5_ratio_definitions d CROSS JOIN m LEFT JOIN inputs i ON i.code=d.ratio_code
 ), calculated AS (
 SELECT r.*,CASE WHEN r.why IS NULL THEN r.num/NULLIF(r.den,0) END AS raw_value FROM result r
 )
 SELECT r.ratio_code,r.ratio_name,r.category,r.formula,r.unit,r.description,r.num,r.den,
        round(r.raw_value,8),public.bb_s5_ratio_status(r.ratio_code,r.raw_value,p_from,p_to),r.why,
        t.green_boundary,t.yellow_boundary,t.direction,t.period_basis,t.provisional,t.benchmark_source,r.display_order
 FROM calculated r LEFT JOIN public.bb_s5_ratio_thresholds t ON t.ratio_code=r.ratio_code
 ORDER BY r.display_order;
$$;

-- 7. Dashboard messages. The backend must supply the authenticated session user's ID,
-- never a user ID or role taken from a browser request. SQL verifies role and account status.
-- Manager approval queue, administrator account requests, own journal statuses for others.
CREATE OR REPLACE FUNCTION public.bb_s5_dashboard_messages(p_user_id bigint)
RETURNS TABLE(message_code text,message_count bigint,severity text,message text)
LANGUAGE plpgsql STABLE SECURITY INVOKER SET search_path=pg_catalog,public AS $$
DECLARE v_role text;
BEGIN
 SELECT upper(r.name) INTO v_role FROM public.users u JOIN public.roles r ON r.id=u.role_id
 WHERE u.id=p_user_id AND upper(u.account_status)='ACTIVE'
 AND (u.suspension_start IS NULL OR u.suspension_start>now() OR (u.suspension_end IS NOT NULL AND u.suspension_end<=now()));
 IF v_role IS NULL OR v_role NOT IN ('ADMIN','ADMINISTRATOR','MANAGER','ACCOUNTANT') THEN
   RAISE EXCEPTION 'Dashboard requires an active authorized user' USING ERRCODE='42501';
 END IF;
 IF v_role='MANAGER' THEN
   RETURN QUERY SELECT 'PENDING_JOURNALS'::text,count(*),'WARNING'::text,
     format('%s standard journal entries awaiting approval',count(*))
   FROM public.journal_entries j WHERE j.status='PENDING' AND j.entry_kind='STANDARD' HAVING count(*)>0;
   RETURN QUERY SELECT 'PENDING_ADJUSTMENTS'::text,count(*),'WARNING'::text,
     format('%s adjusting entries awaiting approval',count(*))
   FROM public.journal_entries j WHERE j.status='PENDING' AND j.entry_kind='ADJUSTING' HAVING count(*)>0;
 ELSIF v_role IN ('ADMIN','ADMINISTRATOR') THEN
   RETURN QUERY SELECT 'PENDING_USER_REQUESTS'::text,count(*),'WARNING'::text,
     format('%s account requests awaiting review',count(*))
   FROM public.user_requests r WHERE upper(r.request_status)='PENDING' HAVING count(*)>0;
 END IF;
 RETURN QUERY SELECT 'MY_PENDING_JOURNALS'::text,count(*),'INFO'::text,
    format('%s of your journal entries are awaiting approval',count(*))
 FROM public.journal_entries j WHERE j.created_by_user_id=p_user_id AND j.status='PENDING' HAVING count(*)>0;
 RETURN QUERY SELECT 'MY_REJECTED_JOURNALS'::text,count(*),'WARNING'::text,
    format('%s of your journal entries are currently rejected',count(*))
 FROM public.journal_entries j WHERE j.created_by_user_id=p_user_id AND j.status='REJECTED' HAVING count(*)>0;
END $$;

-- 8. Single JSON payload for JDBC. NULL,NULL uses latest posted month through latest posted date.
-- Explicit periods require both dates. Message counts always reflect current workflow status.
CREATE OR REPLACE FUNCTION public.bb_s5_dashboard_summary(p_user_id bigint,p_from date DEFAULT NULL,p_to date DEFAULT NULL)
RETURNS jsonb LANGUAGE plpgsql STABLE SECURITY INVOKER SET search_path=pg_catalog,public AS $$
DECLARE v_from date:=p_from; v_to date:=p_to; v_messages jsonb; v_result jsonb;
BEGIN
 SELECT COALESCE(jsonb_agg(to_jsonb(x) ORDER BY x.message_code),'[]'::jsonb) INTO v_messages
 FROM public.bb_s5_dashboard_messages(p_user_id) x;
 IF v_from IS NULL AND v_to IS NULL THEN
   SELECT p.report_from,p.report_to INTO v_from,v_to FROM public.bb_s5_latest_reporting_period() p;
 END IF;
 PERFORM public.bb_s4_validate_period(v_from,v_to);
 SELECT jsonb_build_object('report_from',v_from,'report_to',v_to,'metrics',to_jsonb(m),
   'ratios',(SELECT COALESCE(jsonb_agg(to_jsonb(r) ORDER BY r.display_order),'[]'::jsonb)
             FROM public.bb_s5_calculate_ratios(v_from,v_to) r),
   'messages',v_messages) INTO v_result
 FROM public.bb_s5_financial_metrics(v_from,v_to) m;
 RETURN v_result;
END $$;

-- 9. Backend-only access. No SECURITY DEFINER or direct browser/Supabase RPC access.
ALTER TABLE public.bb_s5_ratio_definitions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.bb_s5_ratio_thresholds ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.bb_s5_account_classifications ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.bb_s5_ratio_definitions,public.bb_s5_ratio_thresholds,public.bb_s5_account_classifications FROM PUBLIC,anon,authenticated;
REVOKE ALL ON FUNCTION public.bb_s5_latest_reporting_period(),public.bb_s5_financial_metrics(date,date),
 public.bb_s5_ratio_status(text,numeric,date,date),public.bb_s5_calculate_ratios(date,date),
 public.bb_s5_dashboard_messages(bigint),public.bb_s5_dashboard_summary(bigint,date,date) FROM PUBLIC,anon,authenticated;
-- Existing JDBC owner can execute. If using a separate DB role, explicitly grant only
-- necessary SELECT/EXECUTE plus RLS read policies to that trusted role; never to browser roles.

-- 10. Transactional verification: abort ALL changes if fixture or classification checks fail.
DO $$
DECLARE m record; r record; expected record; p record; v_latest date;
BEGIN
 SELECT * INTO STRICT m FROM public.bb_s5_financial_metrics(DATE '2010-04-01',DATE '2010-04-30');
 IF ROW(m.current_assets,m.current_liabilities,m.inventory,m.fixed_assets,m.borrowings,m.long_term_borrowings,m.receivables,m.cash,m.sales,m.operating_income)
    IS DISTINCT FROM ROW(17995::numeric,2020::numeric,0::numeric,8800::numeric,0::numeric,0::numeric,3450::numeric,8875::numeric,13425::numeric,4525::numeric)
    OR m.is_balanced IS DISTINCT FROM true THEN
   RAISE EXCEPTION 'Sprint 5 financial metric reconciliation failed: %',row_to_json(m);
 END IF;
 FOR expected IN SELECT * FROM (VALUES
  ('CURRENT_RATIO',17995::numeric/2020),('QUICK_RATIO',17995::numeric/2020),
  ('NET_MARGIN',4525::numeric/13425),('OPERATING_MARGIN',4525::numeric/13425),
  ('ROA',4525::numeric/26795),('ROE',4525::numeric/24775),
  ('DEBT_ASSETS',0::numeric),('DEBT_EQUITY',0::numeric),('LONG_DEBT_EQUITY',0::numeric),
  ('INVENTORY_NWC',0::numeric),('ASSET_TURNOVER',13425::numeric/26795),
  ('FIXED_ASSET_TURNOVER',13425::numeric/8800),('LIABILITIES_ASSETS',2020::numeric/26795),
  ('LIABILITIES_EQUITY',2020::numeric/24775)
 ) x(code,val) LOOP
   SELECT * INTO STRICT r FROM public.bb_s5_calculate_ratios(DATE '2010-04-01',DATE '2010-04-30') WHERE ratio_code=expected.code;
   IF r.value IS DISTINCT FROM round(expected.val,8) OR r.status NOT IN ('GREEN','YELLOW','RED') THEN
     RAISE EXCEPTION 'Ratio % mismatch: expected %, actual %, status %',expected.code,expected.val,r.value,r.status;
   END IF;
 END LOOP;
 IF (SELECT count(*) FROM public.bb_s5_calculate_ratios(DATE '2010-04-01',DATE '2010-04-30'))<>26 THEN
   RAISE EXCEPTION 'Expected 26 ratio definitions';
 END IF;
 IF EXISTS(SELECT 1 FROM public.bb_s5_calculate_ratios(DATE '2010-04-01',DATE '2010-04-30')
    WHERE ratio_code IN ('EPS','INVENTORY_TURNOVER','INTEREST_COVERAGE','GROSS_MARGIN','AR_TURNOVER')
    AND (value IS NOT NULL OR status IS DISTINCT FROM 'NOT_AVAILABLE')) THEN
   RAISE EXCEPTION 'Unavailable ratio incorrectly calculated';
 END IF;
 SELECT * INTO STRICT p FROM public.bb_s5_latest_reporting_period();
 SELECT max(l.transaction_date) INTO v_latest FROM public.ledger_entries l
 JOIN public.journal_entries j ON j.id=l.journal_entry_id WHERE j.status='APPROVED';
 IF p.report_from IS DISTINCT FROM date_trunc('month',v_latest::timestamp)::date
 OR p.report_to IS DISTINCT FROM v_latest OR p.has_posted_data IS DISTINCT FROM true THEN
   RAISE EXCEPTION 'Latest approved/posted period verification failed';
 END IF;
 -- Test boundaries using configured thresholds, so re-running after benchmark research is safe.
 IF EXISTS(SELECT 1 FROM public.bb_s5_ratio_thresholds t
   WHERE public.bb_s5_ratio_status(t.ratio_code,t.green_boundary,DATE '2010-04-01',DATE '2010-04-30') IS DISTINCT FROM 'GREEN'
      OR public.bb_s5_ratio_status(t.ratio_code,t.yellow_boundary,DATE '2010-04-01',DATE '2010-04-30') IS DISTINCT FROM 'YELLOW'
      OR public.bb_s5_ratio_status(t.ratio_code,t.yellow_boundary+CASE WHEN t.direction='HIGHER' THEN -1 ELSE 1 END,DATE '2010-04-01',DATE '2010-04-30') IS DISTINCT FROM 'RED') THEN
   RAISE EXCEPTION 'Threshold boundary verification failed';
 END IF;
 IF public.bb_s5_ratio_status('CURRENT_RATIO',NULL,DATE '2010-04-01',DATE '2010-04-30') IS DISTINCT FROM 'NOT_AVAILABLE' THEN
   RAISE EXCEPTION 'Null status verification failed';
 END IF;
 RAISE NOTICE 'Sprint 5 database checks passed; original accounting data untouched.';
END $$;
COMMIT;

-- 11. Read-only output for review after commit.
SELECT * FROM public.bb_s5_latest_reporting_period();
SELECT * FROM public.bb_s5_financial_metrics(DATE '2010-04-01',DATE '2010-04-30');
SELECT ratio_code,ratio_name,unit,value,status,unavailable_reason,provisional
FROM public.bb_s5_calculate_ratios(DATE '2010-04-01',DATE '2010-04-30');
-- Test with a real authenticated application user ID (substitute your own):
-- SELECT public.bb_s5_dashboard_summary(123::bigint,NULL,NULL);
