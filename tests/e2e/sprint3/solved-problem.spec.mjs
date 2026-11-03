import { test, expect } from '@playwright/test';
import { readFileSync } from 'node:fs';

const f = JSON.parse(readFileSync(new URL('./solved-problem.json', import.meta.url), 'utf8'));
const parse = s => s.split(';').map(item => {
  const i = item.lastIndexOf(':');
  const amount = Number(item.slice(i + 1));
  if (!Number.isFinite(amount)) throw new Error(`Bad amount: ${item}`);
  return { name: item.slice(0, i), cents: Math.round(amount * 100) };
});
const journals = [...f.regular, ...f.adjustments].map(([date, rows]) => ({ date: `2010-${date}`, rows: parse(rows) }));
const balances = parse(f.balances);
const totals = lines => lines.reduce((sum, x) => sum + x.cents, 0);
const amount = name => balances.find(x => x.name === name)?.cents;
const expenseNames = ['Insurance Expense', 'Depreciation Expense', 'Rent Expense', 'Supplies Expense', 'Salaries Expense', 'Telephone Expense', 'Utilities Expense', 'Advertising Expense'];

test('TC-S3-PDF-001 21 regular + 6 adjustments exist', () => {
  expect(f.regular).toHaveLength(21);
  expect(f.adjustments).toHaveLength(6);
});
for (const [idx, entry] of journals.entries()) {
  test(`TC-S3-PDF-${String(idx + 2).padStart(3,'0')} source journal ${idx + 1} balances`, () => {
    expect(entry.date).toMatch(/^2010-04-\d{2}$/);
    expect(entry.rows.length).toBeGreaterThanOrEqual(2);
    expect(entry.rows.some(x => x.cents > 0)).toBeTruthy();
    expect(entry.rows.some(x => x.cents < 0)).toBeTruthy();
    expect(totals(entry.rows)).toBe(0);
  });
}
for (const [idx, entry] of journals.entries()) {
  test(`TC-S3-ACCOUNT-${String(idx + 1).padStart(3,'0')} source journal ${idx + 1} uses only accounts in the solved ledger`, () => {
    const names = new Set(balances.map(b => b.name));
    for (const row of entry.rows) expect(names.has(row.name), `${row.name} is in the general ledger`).toBe(true);
  });
  test(`TC-S3-AMOUNT-${String(idx + 1).padStart(3,'0')} source journal ${idx + 1} has valid exact-cent debit and credit amounts`, () => {
    const dr = entry.rows.filter(r => r.cents > 0).reduce((a,r) => a + r.cents, 0);
    const cr = -entry.rows.filter(r => r.cents < 0).reduce((a,r) => a + r.cents, 0);
    expect(Number.isSafeInteger(dr)).toBe(true);
    expect(Number.isSafeInteger(cr)).toBe(true);
    expect(dr).toBe(cr);
  });
}
for (const [idx, balance] of balances.entries()) {
  test(`TC-S3-LEDGER-${String(idx + 1).padStart(3,'0')} ${balance.name} matches solution`, () => {
    const actual = journals.flatMap(x => x.rows).filter(x => x.name === balance.name).reduce((sum,x) => sum+x.cents,0);
    expect(actual).toBe(balance.cents);
  });
}
test('TC-S3-PDF-029 Adjusted trial balance totals $36,195 each side', () => {
  const debits=balances.filter(x => x.cents > 0).reduce((s,x)=>s+x.cents,0);
  const credits=-balances.filter(x => x.cents < 0).reduce((s,x)=>s+x.cents,0);
  expect(debits).toBe(f.expected.adjustedTrialBalance*100);
  expect(credits).toBe(f.expected.adjustedTrialBalance*100);
});
test('TC-S3-PDF-030 Service revenue is $13,425', () => expect(amount('Service Revenue')).toBe(-f.expected.revenue*100));
test('TC-S3-PDF-031 Total expenses are $8,900', () => {
  expect(expenseNames.reduce((s,name)=>s+amount(name),0)).toBe(f.expected.expenses*100);
});
test('TC-S3-PDF-032 Net income $4,525', () => expect(f.expected.revenue-f.expected.expenses).toBe(f.expected.netIncome));
test('TC-S3-PDF-033 No dividends and retained earnings $4,525', () => {
  expect(amount('Dividends Declared')).toBe(0);
  expect(f.expected.retainedEarnings).toBe(4525);
});
test('TC-S3-PDF-034 Assets are $26,795', () => {
  const assetNames=['Cash','Accounts Receivable','Prepaid Rent','Prepaid Insurance','Supplies','Office Equipment','Accumulated Depreciation'];
  expect(assetNames.reduce((s,x)=>s+amount(x),0)).toBe(f.expected.assets*100);
});
test('TC-S3-PDF-035 Liabilities are $2,020', () => {
  expect(-['Accounts Payable','Salaries Payable','Unearned Revenue'].reduce((s,x)=>s+amount(x),0)).toBe(f.expected.liabilities*100);
});
test('TC-S3-PDF-036 Equity and accounting equation hold', () => {
  expect(f.expected.equity).toBe(20250+f.expected.retainedEarnings);
  expect(f.expected.assets).toBe(f.expected.liabilities+f.expected.equity);
});
test('TC-S3-PDF-037 Closing journal balances', () => {
  expect(totals(parse(f.closing))).toBe(0);
  expect(parse(f.closing).find(x=>x.name==='Service Revenue').cents).toBe(1342500);
});
test('TC-S3-PDF-038 Revenue and all expense accounts close to zero', () => {
  const entries=parse(f.closing);
  for(const name of ['Service Revenue',...expenseNames]) {
    const effect=entries.filter(x=>x.name===name).reduce((s,x)=>s+x.cents,0);
    expect(amount(name)+effect).toBe(0);
  }
});
test('TC-S3-PDF-039 Postclosing balance totals $27,295 each side', () => {
  const entries=[...balances,...parse(f.closing)];
  const sums=new Map();
  for(const x of entries) sums.set(x.name,(sums.get(x.name)||0)+x.cents);
  expect([...sums.values()].filter(x=>x>0).reduce((a,b)=>a+b,0)).toBe(f.expected.postClosingTrialBalance*100);
  expect(-[...sums.values()].filter(x=>x<0).reduce((a,b)=>a+b,0)).toBe(f.expected.postClosingTrialBalance*100);
});
