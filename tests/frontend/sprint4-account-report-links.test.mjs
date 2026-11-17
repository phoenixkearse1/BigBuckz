import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";

const helperSource = readFileSync("frontend/js/financial-report-utils.js", "utf8");
const { accountLedgerLink } = await import(
  "data:text/javascript;base64," + Buffer.from(helperSource).toString("base64")
);

test("account number and name link to the exact existing ledger ID", () => {
  assert.equal(accountLedgerLink(58, "1240000000"),
    '<a class="account-ledger-link" href="ledger.html?id=58">1240000000</a>');
  assert.equal(accountLedgerLink("58", "TestAccount"),
    '<a class="account-ledger-link" href="ledger.html?id=58">TestAccount</a>');
});

test("account display content is escaped, and report summary rows stay plain text", () => {
  assert.equal(accountLedgerLink(7, '<img src=x onerror="x"> & Cash'),
    '<a class="account-ledger-link" href="ledger.html?id=7">&lt;img src=x onerror=&quot;x&quot;&gt; &amp; Cash</a>');
  assert.equal(accountLedgerLink(null, "Undistributed net income (unclosed)"),
    "Undistributed net income (unclosed)");
  assert.equal(accountLedgerLink(0, "Not an account"), "Not an account");
  assert.equal(accountLedgerLink("1\" onclick=\"alert(1)", "Invalid ID"), "Invalid ID");
});

test("trial balance, income statement, and balance sheet link BOTH account fields", () => {
  for (const name of ["trial-balance", "income-statement", "balance-sheet"]) {
    const source=readFileSync(`frontend/js/pages/${name}.js`, "utf8");
    assert.match(source, /accountLedgerLink\(row\.accountId, row\.accountNumber\)/, name + " number");
    assert.match(source, /accountLedgerLink\(row\.accountId, row\.accountName\)/, name + " name");
  }
});

test("existing account and ledger views still have clickable account number and name", () => {
  const paths=["frontend/js/pages/accounts.js","frontend/js/pages/report-accounts.js",
    "frontend/js/pages/report-ledger.js"];
  for (const path of paths) {
    const source=readFileSync(path,"utf8");
    assert.match(source, /account-ledger-link/, path);
    assert.match(source, /ledger\.html\?id=/, path);
  }
});
