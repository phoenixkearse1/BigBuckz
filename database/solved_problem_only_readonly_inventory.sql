-- BigBuckz / SWE 4713 | original solved-problem-only inventory
-- READ ONLY. No table deletion, posting changes or function alterations.
-- Ground truth: tests/e2e/sprint3/solved-problem.json (28 journals, IDs 8..35)
-- For each of the three SELECT queries, run it separately in Supabase SQL Editor.
-- Keep users, roles, authentication, audit logs, migrations, and chart-of-accounts infrastructure.
--
-- Query 1. All nonfixture journals and their dependencies, no guessing.
SELECT j.id AS journal_id, j.entry_date, j.entry_kind, j.status, j.description,
  (SELECT COUNT(*) FROM public.journal_entry_lines l WHERE l.journal_entry_id=j.id) AS line_count,
  (SELECT COUNT(*) FROM public.ledger_entries l WHERE l.journal_entry_id=j.id) AS posted_count,
  (SELECT COUNT(*) FROM public.journal_source_documents d WHERE d.journal_entry_id=j.id) AS attachment_count,
  (SELECT COUNT(*) FROM public.journal_notification_outbox n WHERE n.journal_entry_id=j.id) AS notification_count
FROM public.journal_entries j
WHERE j.id NOT BETWEEN 8 AND 35
ORDER BY j.id;

-- Query 2. Compare ALL expected journal headers and every debit/credit line,
-- not just the financial totals. Zero rows = exact line matching.
WITH expected(journal_id,entry_date,account_name,side,amount) AS (
 VALUES
  (8, DATE '2010-04-04', 'Cash', 'DEBIT', 10000.00),
  (8, DATE '2010-04-04', 'Accounts Receivable', 'DEBIT', 1500.00),
  (8, DATE '2010-04-04', 'Supplies', 'DEBIT', 1250.00),
  (8, DATE '2010-04-04', 'Office Equipment', 'DEBIT', 7500.00),
  (8, DATE '2010-04-04', 'Contributed Capital', 'CREDIT', 20250.00),
  (9, DATE '2010-04-04', 'Prepaid Rent', 'DEBIT', 4500.00),
  (9, DATE '2010-04-04', 'Cash', 'CREDIT', 4500.00),
  (10, DATE '2010-04-04', 'Prepaid Insurance', 'DEBIT', 1800.00),
  (10, DATE '2010-04-04', 'Cash', 'CREDIT', 1800.00),
  (11, DATE '2010-04-06', 'Cash', 'DEBIT', 3000.00),
  (11, DATE '2010-04-06', 'Unearned Revenue', 'CREDIT', 3000.00),
  (12, DATE '2010-04-07', 'Office Equipment', 'DEBIT', 1800.00),
  (12, DATE '2010-04-07', 'Accounts Payable', 'CREDIT', 1800.00),
  (13, DATE '2010-04-08', 'Cash', 'DEBIT', 800.00),
  (13, DATE '2010-04-08', 'Accounts Receivable', 'CREDIT', 800.00),
  (14, DATE '2010-04-11', 'Advertising Expense', 'DEBIT', 120.00),
  (14, DATE '2010-04-11', 'Cash', 'CREDIT', 120.00),
  (15, DATE '2010-04-12', 'Accounts Payable', 'DEBIT', 800.00),
  (15, DATE '2010-04-12', 'Cash', 'CREDIT', 800.00),
  (16, DATE '2010-04-15', 'Accounts Receivable', 'DEBIT', 2250.00),
  (16, DATE '2010-04-15', 'Service Revenue', 'CREDIT', 2250.00),
  (17, DATE '2010-04-15', 'Salaries Expense', 'DEBIT', 400.00),
  (17, DATE '2010-04-15', 'Cash', 'CREDIT', 400.00),
  (18, DATE '2010-04-15', 'Cash', 'DEBIT', 3175.00),
  (18, DATE '2010-04-15', 'Service Revenue', 'CREDIT', 3175.00),
  (19, DATE '2010-04-18', 'Supplies', 'DEBIT', 750.00),
  (19, DATE '2010-04-18', 'Cash', 'CREDIT', 750.00),
  (20, DATE '2010-04-22', 'Accounts Receivable', 'DEBIT', 1100.00),
  (20, DATE '2010-04-22', 'Service Revenue', 'CREDIT', 1100.00),
  (21, DATE '2010-04-22', 'Cash', 'DEBIT', 1850.00),
  (21, DATE '2010-04-22', 'Service Revenue', 'CREDIT', 1850.00),
  (22, DATE '2010-04-25', 'Cash', 'DEBIT', 1600.00),
  (22, DATE '2010-04-25', 'Accounts Receivable', 'CREDIT', 1600.00),
  (23, DATE '2010-04-27', 'Salaries Expense', 'DEBIT', 400.00),
  (23, DATE '2010-04-27', 'Cash', 'CREDIT', 400.00),
  (24, DATE '2010-04-28', 'Telephone Expense', 'DEBIT', 130.00),
  (24, DATE '2010-04-28', 'Cash', 'CREDIT', 130.00),
  (25, DATE '2010-04-29', 'Utilities Expense', 'DEBIT', 200.00),
  (25, DATE '2010-04-29', 'Cash', 'CREDIT', 200.00),
  (26, DATE '2010-04-29', 'Cash', 'DEBIT', 2050.00),
  (26, DATE '2010-04-29', 'Service Revenue', 'CREDIT', 2050.00),
  (27, DATE '2010-04-29', 'Accounts Receivable', 'DEBIT', 1000.00),
  (27, DATE '2010-04-29', 'Service Revenue', 'CREDIT', 1000.00),
  (28, DATE '2010-04-29', 'Salaries Expense', 'DEBIT', 4500.00),
  (28, DATE '2010-04-29', 'Cash', 'CREDIT', 4500.00),
  (29, DATE '2010-04-30', 'Insurance Expense', 'DEBIT', 150.00),
  (29, DATE '2010-04-30', 'Prepaid Insurance', 'CREDIT', 150.00),
  (30, DATE '2010-04-30', 'Supplies Expense', 'DEBIT', 980.00),
  (30, DATE '2010-04-30', 'Supplies', 'CREDIT', 980.00),
  (31, DATE '2010-04-30', 'Depreciation Expense', 'DEBIT', 500.00),
  (31, DATE '2010-04-30', 'Accumulated Depreciation', 'CREDIT', 500.00),
  (32, DATE '2010-04-30', 'Salaries Expense', 'DEBIT', 20.00),
  (32, DATE '2010-04-30', 'Salaries Payable', 'CREDIT', 20.00),
  (33, DATE '2010-04-30', 'Rent Expense', 'DEBIT', 1500.00),
  (33, DATE '2010-04-30', 'Prepaid Rent', 'CREDIT', 1500.00),
  (34, DATE '2010-04-30', 'Unearned Revenue', 'DEBIT', 2000.00),
  (34, DATE '2010-04-30', 'Service Revenue', 'CREDIT', 2000.00),
  (35, DATE '2010-04-30', 'Service Revenue', 'DEBIT', 13425.00),
  (35, DATE '2010-04-30', 'Insurance Expense', 'CREDIT', 150.00),
  (35, DATE '2010-04-30', 'Depreciation Expense', 'CREDIT', 500.00),
  (35, DATE '2010-04-30', 'Rent Expense', 'CREDIT', 1500.00),
  (35, DATE '2010-04-30', 'Supplies Expense', 'CREDIT', 980.00),
  (35, DATE '2010-04-30', 'Salaries Expense', 'CREDIT', 5320.00),
  (35, DATE '2010-04-30', 'Telephone Expense', 'CREDIT', 130.00),
  (35, DATE '2010-04-30', 'Utilities Expense', 'CREDIT', 200.00),
  (35, DATE '2010-04-30', 'Advertising Expense', 'CREDIT', 120.00),
  (35, DATE '2010-04-30', 'Retained Earnings', 'CREDIT', 4525.00)
), expected_lines AS (
 SELECT journal_id, account_name,side,amount,
   COUNT(*) AS qty
 FROM expected GROUP BY journal_id,account_name,side,amount
), actual_lines AS (
 SELECT l.journal_entry_id AS journal_id,a.account_name,l.side,l.amount,COUNT(*) AS qty
 FROM public.journal_entry_lines l
 JOIN public.accounts a ON a.id=l.account_id
 WHERE l.journal_entry_id BETWEEN 8 AND 35
 GROUP BY l.journal_entry_id,a.account_name,l.side,l.amount
), differences AS (
 SELECT COALESCE(e.journal_id,a.journal_id) AS journal_id,
        COALESCE(e.account_name,a.account_name) AS account_name,
        COALESCE(e.side,a.side) AS side,
        COALESCE(e.amount,a.amount) AS amount,
        COALESCE(e.qty,0) AS expected_count,
        COALESCE(a.qty,0) AS actual_count
 FROM expected_lines e FULL JOIN actual_lines a
 USING (journal_id,account_name,side,amount)
 WHERE COALESCE(e.qty,0)<>COALESCE(a.qty,0)
), header_differences AS (
 SELECT j.id AS journal_id, j.entry_date, e.entry_date AS expected_date, j.status
 FROM public.journal_entries j
 JOIN (SELECT DISTINCT journal_id,entry_date FROM expected) e ON e.journal_id=j.id
 WHERE j.entry_date<>e.entry_date OR j.status<>'APPROVED'
)
SELECT 'line_mismatch' AS issue,d.journal_id,d.account_name,d.side,
       d.amount,d.expected_count,d.actual_count,NULL::date AS actual_date,NULL::date AS expected_date
FROM differences d
UNION ALL
SELECT 'header_mismatch',h.journal_id,h.status,NULL,NULL,NULL,NULL,h.entry_date,h.expected_date
FROM header_differences h
UNION ALL
SELECT 'missing_journal',e.journal_id,NULL,NULL,NULL,NULL,NULL,NULL,e.entry_date
FROM (SELECT DISTINCT journal_id,entry_date FROM expected) e
WHERE NOT EXISTS (SELECT 1 FROM public.journal_entries j WHERE j.id=e.journal_id)
ORDER BY journal_id,issue,account_name;

-- Query 3. Identify accounts with activity outside original 28 journals,
-- and whether they carry nonzero initial balances (do NOT automatically zero these).
SELECT a.id AS account_id,a.account_number,a.account_name,a.initial_balance,a.normal_side,
 COUNT(l.id) FILTER (WHERE l.journal_entry_id NOT BETWEEN 8 AND 35) AS extra_posting_count,
 COALESCE(SUM(l.debit-l.credit) FILTER (WHERE l.journal_entry_id NOT BETWEEN 8 AND 35),0) AS extra_debit_minus_credit
FROM public.accounts a
LEFT JOIN public.ledger_entries l ON l.account_id=a.id
GROUP BY a.id,a.account_number,a.account_name,a.initial_balance,a.normal_side
HAVING COUNT(l.id) FILTER (WHERE l.journal_entry_id NOT BETWEEN 8 AND 35)>0
   OR a.initial_balance<>0
ORDER BY a.account_number;
