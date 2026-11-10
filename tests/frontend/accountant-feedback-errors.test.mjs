import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';

const read = path => readFileSync(new URL(path, import.meta.url), 'utf8');
test('shared authenticated and public forms initialize error visibility', () => {
  assert.match(read('../../frontend/js/layout.js'), /initializeErrorExperience\(\)/);
  assert.match(read('../../frontend/js/validation.js'), /initializeErrorExperience\(\)/);
});
test('error notices can be dismissed and scroll into view', () => {
  const source = read('../../frontend/js/error-experience.js');
  assert.match(source, /scrollIntoView\(\{ behavior: "smooth"/);
  assert.match(source, /aria-label", "Dismiss error message"/);
  assert.match(source, /node\.classList\.add\("hidden"\)/);
  assert.match(source, /MutationObserver/);
  assert.match(source, /initialized/);
});
test('audit history highlights changed fields distinctly and escapes values', () => {
  const source = read('../../frontend/js/pages/event-logs.js');
  assert.match(source, /changedSnapshotKeys\(r\.beforeData, r\.afterData\)/);
  assert.match(source, /escapeHtml\(json\)/);
  assert.match(source, /audit-value-\$\{side\}/);
  const css = read('../../frontend/css/components.css');
  assert.match(css, /\.audit-value-before/);
  assert.match(css, /\.audit-value-after/);
});
test('account details uses matching old/new styles', () => {
  const source = read('../../frontend/js/pages/account-details.js');
  assert.match(source, /prettyEventData\(event\.beforeData, changedKeys\(event\.beforeData,event\.afterData\), "before"\)/);
  assert.match(source, /prettyEventData\(event\.afterData, changedKeys\(event\.beforeData,event\.afterData\), "after"\)/);
});
test('draft deletion guard diagnostics do not change production data', () => {
  const sql = read('../../database/verify_draft_deletion_guard.sql');
  assert.match(sql, /pg_get_functiondef/);
  assert.doesNotMatch(sql, /\b(?:UPDATE|INSERT|DELETE FROM|ALTER|DROP|CREATE|TRUNCATE)\s+(?:TABLE\s+)?public\./i);
});

test('saved drafts have a direct route from journalizing', () => {
  const journal = read('../../frontend/pages/journal-entry.html');
  const register = read('../../frontend/js/pages/journals.js');
  assert.match(journal, /href="journals\.html\?status=DRAFT"/);
  assert.match(register, /get\("status"\) === "DRAFT"/);
});
