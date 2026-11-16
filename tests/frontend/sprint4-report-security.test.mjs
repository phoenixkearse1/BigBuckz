import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";

const source = readFileSync("frontend/js/financial-report-utils.js", "utf8");
const { escapeHtml } = await import("data:text/javascript;base64," + Buffer.from(source).toString("base64"));

test("escapes unsafe HTML and attribute characters without changing normal account names", () => {
  assert.equal(escapeHtml(`Cash & Equivalents <img src=x onerror="evil()">' `),
    "Cash &amp; Equivalents &lt;img src=x onerror=&quot;evil()&quot;&gt;&#39; ");
  assert.equal(escapeHtml("Prepaid Insurance"), "Prepaid Insurance");
  assert.equal(escapeHtml(null), "");
});

test("Sprint 4 accounting templates use common escaping for database-supplied text", () => {
  const paths = [
    "frontend/js/pages/adjusting-entries.js",
    "frontend/js/pages/adjusting-entry.js",
    "frontend/js/pages/journal-detail.js",
    "frontend/js/pages/trial-balance.js",
    "frontend/js/pages/income-statement.js",
    "frontend/js/pages/balance-sheet.js",
  ];
  for (const path of paths) {
    const content = readFileSync(path, "utf8");
    assert.match(content, /import\s*\{[^}]*escapeHtml[^}]*\}\s*from/, path);
    assert.match(content, /escapeHtml\(/, path);
  }
});

test("legacy journal layout and dialogs are not removed by Sprint 4 styles", () => {
  const css=readFileSync("frontend/css/journal.css","utf8");
  for(const selector of [".journal-grid", ".journal-error", ".journal-success",
      ".journal-status", ".journal-dialog", ".journal-line-form"]) {
    assert.ok(css.includes(selector), `Missing ${selector}`);
  }
});

test("new pages do not retain broken encoding markers", () => {
  for (const name of ["adjusting-entry", "journal-detail", "journal-entry",
      "ledger", "report-ledger", "reports"]) {
    const html=readFileSync(`frontend/pages/${name}.html`,"utf8");
    assert.ok(!html.includes("â†"), name);
    assert.ok(!html.includes("â˜"), name);
  }
});
