import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';

const file = path => readFileSync(new URL(path, import.meta.url), 'utf8');

test('confirmation modal provides accessible labels and safe cancel paths', () => {
  const source = file('../../frontend/js/confirm-dialog.js');
  assert.match(source, /showModal\(\)/);
  assert.match(source, /aria-labelledby/);
  assert.match(source, /aria-describedby/);
  assert.match(source, /addEventListener\("cancel"/);
  assert.match(source, /finish\(false\)/);
  assert.match(source, /dialog\.remove\(\)/);
  assert.match(source, /destructive \? "btn-danger"/);
});

for (const page of ['journals', 'journal-entry', 'journal-detail', 'account-details', 'users']) {
  test(`${page} uses shared confirmation instead of native confirm()`, () => {
    const source = file(`../../frontend/js/pages/${page}.js`);
    assert.match(source, /requestConfirmation/);
    assert.doesNotMatch(source, /(?:window\.)?confirm\s*\(/);
  });
}

test('confirmation dialog styles are shared globally', () => {
  const css = file('../../frontend/css/components.css');
  assert.match(css, /\.bb-confirm-dialog::backdrop/);
  assert.match(css, /\.bb-confirm-actions/);
});
