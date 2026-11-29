import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";

const file = p => readFileSync(p, "utf8");
const headings = html => [...html.matchAll(/<th(?:\s[^>]*)?>([^<]*)<\/th>/g)].map(m => m[1]);

test("journal detail places PR directly after description and keeps six-cell totals", () => {
    const html=file("frontend/pages/journal-detail.html");
    const labels=headings(html);
    assert.deepEqual(labels.slice(0, 6), ["#", "Account", "Description", "PR", "Debit", "Credit"]);
    assert.match(html, /<td colspan="4">Totals<\/td>/);
    const js=file("frontend/js/pages/journal-detail.js");
    assert.match(js, /postingReference\(line, journal.status === "APPROVED"\)/);
    assert.match(js, /journal-pr-cell/);
    assert.match(js, /ledger\.html\?id=/);
});

test("account ledger and general ledger report place PR after description", () => {
    const ledger=headings(file("frontend/pages/ledger.html"));
    assert.deepEqual(ledger.slice(0,6),["Date","Description","PR","Debit","Credit","Balance"]);
    const report=headings(file("frontend/pages/report-ledger.html"));
    assert.deepEqual(report.slice(0,9),["Account Number","Account Name","Date","Description","Journal Ref","Debit","Credit","Running Balance","Posted At"]);
    const js=file("frontend/js/pages/report-ledger.js");
    const start=js.indexOf('<td>${escapeHtml(r.description)}</td>');
    assert.ok(start>=0);
    const after=js.slice(start,start+300);
    assert.ok(after.indexOf("journal-detail.html")<after.indexOf("money(r.debit)"));
});

test("journal and register numerical columns preserve tabular alignment", () => {
    const css=file("frontend/css/journal.css");
    assert.match(file("frontend/pages/journals.html"), /journal-register-table/);
    assert.match(css, /\.journal-register-table td:nth-child\(8\)/);
    assert.match(css, /\.journal-register-table td:nth-child\(9\)/);
    assert.match(css, /\.journal-detail-table #detailLines td:nth-child\(6\)/);
    assert.match(css, /\.accounting-journal-table #journalLines td:nth-child\(4\)/);
    assert.match(css, /font-variant-numeric:\s*tabular-nums/);
    assert.match(css, /text-align:\s*center/);
});
