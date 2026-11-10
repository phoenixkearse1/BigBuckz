import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
const source = path => readFileSync(new URL(path, import.meta.url), 'utf8');

test('ledger report links account numbers and names to the same ledger', () => {
  const script = source('../../frontend/js/pages/report-ledger.js');
  const target = 'ledger.html?id=${encodeURIComponent(r.accountId)}';
  assert.equal(script.split(target).length - 1, 2);
  assert.match(script, /account-ledger-link/);
});

test('journal edit selection is visible and clears when line form is cleared', () => {
  const script = source('../../frontend/js/pages/journal-entry.js');
  const styles = source('../../frontend/css/journal.css');
  assert.match(script, /journal-line-selected/);
  assert.match(script, /data-line-id/);
  assert.match(script, /editingLineId = null;\s*document\.querySelector\("#saveLine"\)/);
  assert.match(styles, /#journalLines tr\.journal-line-selected/);
});

test('duplicate-account error catalog SQL does not overwrite existing messages', () => {
  const sql = source('../../database/sprint3_duplicate_account_message_check.sql');
  assert.match(sql, /ON CONFLICT \(error_code\) DO NOTHING/);
  assert.match(sql, /'JRN011'/);
});
