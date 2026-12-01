import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
const read = p => fs.readFileSync(p,'utf8');
const dynamic = async p => import('data:text/javascript;base64,'+Buffer.from(read(p)).toString('base64'));
const {journalReference} = await dynamic('frontend/js/journal-reference.js');
const {nonZeroReportRows} = await dynamic('frontend/js/financial-report-utils.js');

test('PR is a journal reference, not an account number',()=>{
  assert.equal(journalReference(1),'JE-0001');
  assert.equal(journalReference(12345),'JE-12345');
  assert.equal(journalReference(null),'—');
  for (const p of ['ledger','report-ledger','journals','journal-detail','event-logs']) {
    assert.match(read('frontend/js/pages/'+p+'.js'),/journalReference\(/);
  }
});
test('zero account rows are hidden, real balances and negative contra balances remain',()=>{
  const rows=[
    {debitBalance:'0.00',creditBalance:'0.00'},
    {debitBalance:'5.00',creditBalance:'0.00'},
    {debitBalance:'0.00',creditBalance:'-0.01'}
  ];
  assert.deepEqual(nonZeroReportRows(rows,['debitBalance','creditBalance']),rows.slice(1));
  assert.equal(nonZeroReportRows([{amount:'0.00'},{amount:'-500.00'}],['amount']).length,1);
  assert.equal(nonZeroReportRows([{periodAmount:'0.00'},{periodAmount:'0.01'}],['periodAmount']).length,1);
});
test('every financial statement offers a View PDF button',()=>{
  for(const p of ['trial-balance','income-statement','balance-sheet','retained-earnings']) {
    assert.match(read('frontend/pages/'+p+'.html'),/id="previewPdf"/);
  }
  assert.match(read('frontend/js/financial-report-page.js'),/downloadReport\(selectedReport\(\), dates, "pdf"\)/);
});
test('journal documents can be previewed without risking HTML execution',()=>{
  const helper=read('frontend/js/attachment-preview.js');
  assert.match(helper,/application\/pdf/);
  assert.match(helper,/image\/png/);
  assert.doesNotMatch(helper,/text\/html/);
  for(const p of ['journal-entry','journal-detail','adjusting-entry']) {
    assert.match(read('frontend/js/pages/'+p+'.js'),/data-preview/);
  }
});
test('report totals have double rules and audit changes are prominent',()=>{
  assert.match(read('frontend/css/financial-reports.css'),/border-bottom:\s*4px double/);
  assert.match(read('frontend/css/components.css'),/\.audit-value-after\s*\{/);
});
