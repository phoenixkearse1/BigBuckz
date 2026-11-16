import { financialReportApi } from "../financial-report-api.js";
import { initializeFinancialReportPage } from "../financial-report-page.js";
import { clearError, money, showError, escapeHtml } from "../financial-report-utils.js";

const page = initializeFinancialReportPage();
const asOf = document.querySelector("#asOfDate");
asOf.value = page.todayLocal();
function dates() { if (!asOf.value) throw new Error("Choose an as-of date."); return { asOf: asOf.value }; }

async function generate() {
	page.ensureManager();
	clearError(page.errorBox);
	const selected = dates();
	const [rows, summary] = await Promise.all([financialReportApi.getBalanceSheet(selected.asOf), financialReportApi.getSummary(selected.asOf, selected.asOf)]);
	page.setContentVisible(rows.length > 0, "No balance-sheet rows were returned for this date.");
	if (!rows.length) return;
	document.querySelector("#reportRows").innerHTML = rows.map(row => `<tr><td>${escapeHtml(row.section ?? "—")}</td><td>${escapeHtml(row.accountNumber ?? "—")}</td><td>${row.accountId != null ? `<a class="account-ledger-link" href="ledger.html?id=${encodeURIComponent(row.accountId)}">${escapeHtml(row.accountName ?? "—")}</a>` : (row.accountName ?? "—")}</td><td class="money">${money(row.amount)}</td></tr>`).join("");
	document.querySelector("#summaryAssets").textContent = money(summary.assets);
	document.querySelector("#summaryLiabilities").textContent = money(summary.liabilities);
	document.querySelector("#summaryEquity").textContent = money(summary.equity);
	document.querySelector("#balanceMessage").textContent = summary.balanceSheetBalanced ? `Balanced. Difference: ${money(summary.balanceSheetDifference)}.` : `Not balanced. Difference: ${money(summary.balanceSheetDifference)}.`;
}

document.querySelector("#generateReport").addEventListener("click", () => generate().catch(error => showError(page.errorBox, error)));
page.bindActions("balance-sheet", dates);
