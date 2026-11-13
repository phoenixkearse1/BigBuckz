#!/usr/bin/env python3
"""Offline BigBuckz Sprint 4 numeric reconciliation on the original pg_dump backup.

Usage: python tests/verify_sprint4_backup.py '/path/to/SupabaseBackup(1).zip'
Does NOT write or connect to the database. Uses exact decimal arithmetic and the
ledger_entries table, not the legacy ledger_postings table.
"""
import csv
from collections import defaultdict, Counter
from decimal import Decimal
from io import StringIO
from pathlib import Path
import re
import sys
import zipfile

ZERO = Decimal('0.00')


def dump_rows(sql, table):
    pattern = re.compile(r'COPY "public"\."' + re.escape(table) +
                         r'" \(([^\n]+)\) FROM stdin;\n(.*?)\n\\\.', re.S)
    match = pattern.search(sql)
    assert match, f'Missing COPY section for {table}'
    cols = [col.strip().strip('"') for col in match.group(1).split(',')]
    body = match.group(2)
    out = []
    for row in csv.reader(StringIO(body), delimiter='\t', quoting=csv.QUOTE_NONE):
        out.append(dict(zip(cols, (None if cell == r'\N' else cell for cell in row))))
    return out


def dec(value):
    return Decimal(value or '0.00')


def snapshot(accounts, ledger, as_of):
    amounts = {}
    for account in accounts:
        opening = dec(account['initial_balance']) * (1 if account['normal_side'] == 'DEBIT' else -1)
        posted = sum((dec(p['debit'])-dec(p['credit']) for p in ledger
                     if p['account_id'] == account['id'] and p['transaction_date'] <= as_of), ZERO)
        amounts[account['id']] = opening + posted
    return amounts


def main(zip_path):
    with zipfile.ZipFile(zip_path) as archive:
        assert {'schema.sql','data.sql','roles.sql'} <= set(archive.namelist())
        schema = archive.read('schema.sql').decode('utf-8')
        data = archive.read('data.sql').decode('utf-8')
    for requirement in ['public"."ledger_entries', 'public"."journal_entries',
                        'public"."accounts', 'bb_s3_on_status_change', 'bb_s3_guard_journal_header']:
        assert requirement in schema, f'Unsupported source backup: {requirement}'
    journals = dump_rows(data, 'journal_entries')
    journal_lines = dump_rows(data, 'journal_entry_lines')
    ledger = dump_rows(data, 'ledger_entries')
    accounts = dump_rows(data, 'accounts')
    categories = {c['id']: c['category_name'] for c in dump_rows(data,'account_categories')}
    journal_by_id = {j['id']: j for j in journals}
    line_by_id = {l['id']: l for l in journal_lines}
    account_by_id = {a['id']: a for a in accounts}

    assert len(journal_by_id) == len(journals)
    assert len(line_by_id) == len(journal_lines)
    assert len(account_by_id) == len(accounts)
    assert len({p['journal_entry_line_id'] for p in ledger}) == len(ledger), 'Duplicate posted line'
    assert all(journal_by_id[p['journal_entry_id']]['status'] == 'APPROVED' for p in ledger)
    assert all(p['journal_entry_line_id'] in line_by_id for p in ledger)
    assert all(p['account_id'] in account_by_id for p in ledger)
    for p in ledger:
        line = line_by_id[p['journal_entry_line_id']]
        assert p['account_id'] == line['account_id']
        assert p['journal_entry_id'] == line['journal_entry_id']
        assert dec(p['debit']) == (dec(line['amount']) if line['side'] == 'DEBIT' else ZERO)
        assert dec(p['credit']) == (dec(line['amount']) if line['side'] == 'CREDIT' else ZERO)

    posted_counts = Counter(p['journal_entry_id'] for p in ledger)
    expected_counts = Counter(l['journal_entry_id'] for l in journal_lines)
    for j in journals:
        expected = expected_counts[j['id']] if j['status'] == 'APPROVED' else 0
        assert posted_counts[j['id']] == expected, f'Posting mismatch for journal {j["id"]}'
    for j in journals:
        if j['status'] == 'APPROVED':
            lines = [l for l in journal_lines if l['journal_entry_id'] == j['id']]
            debits = sum((dec(l['amount']) for l in lines if l['side']=='DEBIT'), ZERO)
            credits = sum((dec(l['amount']) for l in lines if l['side']=='CREDIT'), ZERO)
            assert debits == credits, f'Unbalanced approved journal {j["id"]}'

    as_of = '2026-11-13'
    balances = snapshot(accounts,ledger,as_of)
    tb_debit = sum((max(v,ZERO) for v in balances.values()), ZERO)
    tb_credit = sum((max(-v,ZERO) for v in balances.values()), ZERO)
    assets = sum((v for id,v in balances.items() if categories[account_by_id[id]['category_id']]=='Asset'), ZERO)
    liabilities = sum((-v for id,v in balances.items() if categories[account_by_id[id]['category_id']]=='Liability'), ZERO)
    capital = sum((-v for id,v in balances.items() if categories[account_by_id[id]['category_id']]=='Equity'), ZERO)
    income = sum((-v for id,v in balances.items() if categories[account_by_id[id]['category_id']]=='Revenue'), ZERO)
    income -= sum((v for id,v in balances.items() if categories[account_by_id[id]['category_id']]=='Expense'), ZERO)
    equity = capital + income
    opening_difference = sum((dec(a['initial_balance'])*(1 if a['normal_side']=='DEBIT' else -1)
                              for a in accounts),ZERO)
    assert tb_debit-tb_credit == opening_difference, 'Journal posting imbalance'
    assert assets-liabilities-equity == opening_difference, 'Balance sheet and trial balance disagree'

    print('SOURCE BACKUP CHECKS PASSED')
    print('Journal statuses:', dict(Counter(j['status'] for j in journals)))
    print('Accounts:',len(accounts),'Journals:',len(journals),'Lines:',len(journal_lines),'Ledger postings:',len(ledger))
    print('Trial Balance Debit:',tb_debit,'Credit:',tb_credit,'Difference:',tb_debit-tb_credit)
    print('Balance Sheet Assets:',assets,'Liabilities:',liabilities,'Equity (inc. unclosed income):',equity)
    print('Opening balance imbalance:', opening_difference)
    if opening_difference:
        print('ACCOUNTING WARNING: existing opening balances are NOT balanced; do not fabricate an offsetting account.')
        for a in accounts:
            if dec(a['initial_balance']) != ZERO:
                print('  Opening balance:',a['account_number'],a['account_name'],a['initial_balance'],a['normal_side'])
    print('Validated: no unapproved or duplicate postings, all approved journals balanced, posted ledger matches lines.')

if __name__=='__main__':
    if len(sys.argv) != 2: raise SystemExit('Usage: verify_sprint4_backup.py path_to_backup.zip')
    main(Path(sys.argv[1]))
