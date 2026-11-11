import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";

const read = path => readFileSync(new URL(path, import.meta.url), "utf8");

test("Accountant dashboard number and name both link to the account ledger", () => {
  const source = read("../../frontend/js/pages/dashboard.js");
  assert.match(source, /<td>\$\{accountLink\(account, account\.accountNumber\)\}<\/td>/);
  assert.match(source, /<td>\$\{accountLink\(account, account\.accountName\)\}<\/td>/);
  assert.match(source, /ledger\.html\?id=\$\{encodeURIComponent\(account\.accountId\)\}/);
  assert.match(source, /escapeHtml\(label\)/);
});

test("Ledger header displays clickable account name and number", () => {
  const html = read("../../frontend/pages/ledger.html");
  const script = read("../../frontend/js/pages/ledger.js");
  assert.match(html, /<a class="account-ledger-link" id="ledgerAccountName"/);
  assert.match(html, /<a class="account-ledger-link" id="ledgerAccountNumber"/);
  assert.match(script, /querySelector\("#ledgerAccountName"\)\.href = detailsHref/);
  assert.match(script, /querySelector\("#ledgerAccountNumber"\)\.href = detailsHref/);
});

test("Other account reference tables retain clickable names and numbers", () => {
  for (const page of ["accounts", "report-accounts", "report-ledger"]) {
    const script = read(`../../frontend/js/pages/${page}.js`);
    assert.match(script, /account-ledger-link/);
    assert.match(script, /ledger\.html\?id=/);
  }
  for (const page of ["journal-entry", "journal-detail", "journals"]) {
    assert.match(read(`../../frontend/js/pages/${page}.js`), /ledger\.html\?id=/);
  }
  assert.match(read("../../frontend/js/pages/event-logs.js"), /ledger\.html\?id=/);
});
