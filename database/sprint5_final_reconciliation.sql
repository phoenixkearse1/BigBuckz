-- Final Sprint 5 refinement. No journal, ledger or chart-of-accounts mutations.
BEGIN;
SET LOCAL lock_timeout='5s';
SET LOCAL statement_timeout='120s';
UPDATE public.bb_s5_ratio_definitions SET formula='EBIT / Sales', description='Course handout: profit before interest and taxes divided by sales.' WHERE ratio_code='OPERATING_MARGIN';
UPDATE public.bb_s5_ratio_definitions SET formula='Accounts receivable / (Period sales / Calendar days in period)', description='Course handout alternative: ending receivables divided by average daily sales; uses actual selected calendar days.' WHERE ratio_code='COLLECTION_PERIOD';
UPDATE public.bb_s5_ratio_definitions SET description='Current assets divided by current liabilities, including short-term unearned revenue. Solved problem page 10 prints a subtotal of 1,020 before unearned revenue; that alternative gives 17.64x for April 2010.' WHERE ratio_code='CURRENT_RATIO';
UPDATE public.bb_s5_ratio_definitions SET description='Course formula includes prepaid assets and subtracts inventory only. April solved-problem printed subtotal gives 17.64x; including short-term unearned revenue gives 8.91x.' WHERE ratio_code='QUICK_RATIO';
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
  ('OPERATING_MARGIN',m.ebit,m.sales,m.has_period_activity AND m.unclassified_income=0,'No period activity or incomplete income classification'),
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
  ('COLLECTION_PERIOD',m.receivables,m.sales/(p_to-p_from+1),m.has_period_activity AND m.unclassified_income=0 AND m.unclassified_current_assets=0,'Requires period sales and complete classifications'),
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


-- Research-informed screening policy, not universal industry norms.
UPDATE public.bb_s5_ratio_thresholds SET green_boundary=1.5,yellow_boundary=1,provisional=false,benchmark_source='Business Queensland and BDC liquidity guidance; classroom cutoffs: https://www.business.qld.gov.au/running-business/finance/improve-performance/ratios/infographic-transcript' WHERE ratio_code='CURRENT_RATIO';
UPDATE public.bb_s5_ratio_thresholds SET green_boundary=1.2,yellow_boundary=1,provisional=false,benchmark_source='Atlanta Fed credit guide and BDC; thresholds adapted to course quick-ratio formula (includes prepaids): https://www.frbatlanta.org/-/media/documents/banking/publications/directors-guide-to-credit.pdf' WHERE ratio_code='QUICK_RATIO';
UPDATE public.bb_s5_ratio_thresholds SET green_boundary=.0703,yellow_boundary=.035,provisional=false,benchmark_source='NYU Stern Jan 2026 US Business & Consumer Services net margin 7.03%; yellow cutoff is project policy: https://pages.stern.nyu.edu/~adamodar/New_Home_Page/datafile/margin.html' WHERE ratio_code='NET_MARGIN';
UPDATE public.bb_s5_ratio_thresholds SET green_boundary=.1227,yellow_boundary=.06,provisional=false,benchmark_source='NYU Stern Jan 2026 sector pretax operating margin 12.27%; yellow cutoff is project policy: https://pages.stern.nyu.edu/~adamodar/New_Home_Page/datafile/margin.html' WHERE ratio_code='OPERATING_MARGIN';
UPDATE public.bb_s5_ratio_thresholds SET green_boundary=.3338,yellow_boundary=.16,provisional=false,benchmark_source='NYU Stern Jan 2026 sector gross margin 33.38%; yellow cutoff is project policy: https://pages.stern.nyu.edu/~adamodar/New_Home_Page/datafile/margin.html' WHERE ratio_code='GROSS_MARGIN';
UPDATE public.bb_s5_ratio_thresholds SET green_boundary=.182/12,yellow_boundary=.091/12,provisional=false,benchmark_source='NYU Stern Jan 2026 sector annual ROE 18.20%; simple division by 12 is a project monthly screening approximation, not an observed monthly average: https://pages.stern.nyu.edu/~adamodar/New_Home_Page/datafile/roe.html' WHERE ratio_code='ROE';
UPDATE public.bb_s5_ratio_thresholds SET green_boundary=2,yellow_boundary=1.5,provisional=false,benchmark_source='Atlanta Fed credit guidance on interest coverage; yellow cutoff is project policy: https://www.atlantafed.org/-/media/documents/banking/publications/guide-for-specialized-credit-activites.pdf' WHERE ratio_code='INTEREST_COVERAGE';
INSERT INTO public.bb_s5_ratio_thresholds(ratio_code,direction,green_boundary,yellow_boundary,period_basis,provisional,benchmark_source) VALUES ('COLLECTION_PERIOD','LOWER',30,45,'ANY',false,'Business Queensland receivable-days target under 30; 45-day warning is project policy; course formula uses total sales: https://www.business.qld.gov.au/running-business/finance/improve-performance/ratios/infographic-transcript') ON CONFLICT(ratio_code) DO UPDATE SET direction=EXCLUDED.direction,green_boundary=EXCLUDED.green_boundary,yellow_boundary=EXCLUDED.yellow_boundary,period_basis=EXCLUDED.period_basis,provisional=EXCLUDED.provisional,benchmark_source=EXCLUDED.benchmark_source;
UPDATE public.bb_s5_ratio_thresholds SET benchmark_source='Project-selected screening band; no directly comparable industry benchmark established. BDC advises industry-specific comparison: https://www.bdc.ca/en/articles-tools/money-finance/manage-finances/financial-ratios-4-ways-assess-business' WHERE provisional;
-- Retain existing invoker security and ACLs, explicitly restrict execution again.
REVOKE ALL ON FUNCTION public.bb_s5_calculate_ratios(date,date) FROM PUBLIC,anon,authenticated;
DO $$
DECLARE s record; r record; expected record;
BEGIN
 SELECT * INTO STRICT s FROM public.bb_s4_financial_summary(DATE '2010-04-01',DATE '2010-04-30');
 IF ROW(s.revenue,s.expenses,s.net_income,s.assets,s.liabilities,s.equity,s.trial_debits,s.trial_credits) IS DISTINCT FROM ROW(13425::numeric,8900::numeric,4525::numeric,26795::numeric,2020::numeric,24775::numeric,36195::numeric,36195::numeric) OR NOT s.is_trial_balanced OR NOT s.is_balance_sheet_balanced THEN RAISE EXCEPTION 'Solved problem reconciliation failed'; END IF;
 FOR expected IN SELECT * FROM (VALUES ('CURRENT_RATIO',17995::numeric/2020),('QUICK_RATIO',17995::numeric/2020),('NET_MARGIN',4525::numeric/13425),('OPERATING_MARGIN',4525::numeric/13425),('ROA',4525::numeric/26795),('ROE',4525::numeric/24775),('ASSET_TURNOVER',13425::numeric/26795),('FIXED_ASSET_TURNOVER',13425::numeric/8800),('COLLECTION_PERIOD',3450::numeric*30/13425),('DEBT_ASSETS',0::numeric),('DEBT_EQUITY',0::numeric),('LONG_DEBT_EQUITY',0::numeric),('INVENTORY_NWC',0::numeric),('LIABILITIES_ASSETS',2020::numeric/26795),('LIABILITIES_EQUITY',2020::numeric/24775)) x(code,val)
 LOOP
 SELECT * INTO STRICT r FROM public.bb_s5_calculate_ratios(DATE '2010-04-01',DATE '2010-04-30') WHERE ratio_code=expected.code;
 IF r.value IS DISTINCT FROM round(expected.val,8) THEN RAISE EXCEPTION 'Ratio mismatch: % expected % actual %',expected.code,expected.val,r.value; END IF;
 END LOOP;
 IF (SELECT count(*) FROM public.bb_s5_calculate_ratios(DATE '2010-04-01',DATE '2010-04-30') WHERE value IS NOT NULL)<>15 THEN RAISE EXCEPTION 'Expected 15 available ratios'; END IF;
 IF EXISTS(SELECT 1 FROM public.bb_s5_ratio_thresholds t WHERE public.bb_s5_ratio_status(t.ratio_code,t.green_boundary,DATE '2010-04-01',DATE '2010-04-30') IS DISTINCT FROM 'GREEN' OR public.bb_s5_ratio_status(t.ratio_code,t.yellow_boundary,DATE '2010-04-01',DATE '2010-04-30') IS DISTINCT FROM 'YELLOW' OR public.bb_s5_ratio_status(t.ratio_code,t.yellow_boundary+CASE WHEN t.direction='HIGHER' THEN -1 ELSE 1 END,DATE '2010-04-01',DATE '2010-04-30') IS DISTINCT FROM 'RED') THEN RAISE EXCEPTION 'Threshold boundary mismatch'; END IF;
END $$;
COMMIT;
