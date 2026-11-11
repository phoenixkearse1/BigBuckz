import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';

const read = path => readFileSync(new URL(path, import.meta.url), 'utf8');

test('Email Users page requires an explicit selectable recipient', () => {
  const html = read('../../frontend/pages/email-user.html');
  assert.match(html, /<select id="recipient" name="recipient" class="select" required>/);
  assert.match(html, /<button class="btn btn-primary" type="submit" disabled>/);
});

test('Email Users no longer silently selects the first user', () => {
  const js = read('../../frontend/js/pages/email-user.js');
  assert.doesNotMatch(js, /\|\|\s*users\[0\]/);
  assert.match(js, /if \(id\)/);
  assert.match(js, /users\.find\(user => String\(user\.id\) === String\(id\)\)/);
  assert.match(js, /if \(!recipient\.value\)/);
  assert.match(js, /api\.sendEmailToUser\(recipient\.value,/);
  assert.match(js, /submitButton\.disabled = !recipient\.value/);
});
