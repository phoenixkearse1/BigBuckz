import { financialReportApi } from "../financial-report-api.js";
import { initializeFinancialReportPage } from "../financial-report-page.js";
import { clearError, money, showError, escapeHtml } from "../financial-report-utils.js";

const page = initializeFinancialReportPage();
const asOf = document.querySelector("#asOfDate");
asOf.value = page.todayLocal();

function dates() {
	if (!asOf.value) throw new Error("Choose an as-of date.");
	return { asOf: asOf.value };
}

async function generate() {
	page.ensureManager();
	clearError(page.errorBox);
	const selected = dates();
	const [rows, summary] = await Promise.all([
		financialReportApi.getTrialBalance(selected.asOf),
		financialReportApi.getSummary(selected.asOf, selected.asOf)
	]);
	page.setContentVisible(rows.length > 0, "No trial-balance rows were returned for this date.");
	if (!rows.length) return;
	document.querySelector("#reportRows").innerHTML = rows.map(row => `<tr><td>${escapeHtml(row.accountNumber ?? "—")}</td><td>${row.accountId != null ? `<a class="account-ledger-link" href="ledger.html?id=${encodeURIComponent(row.accountId)}">${escapeHtml(row.accountName ?? "—")}</a>` : (row.accountName ?? "—")}</td><td>${escapeHtml(row.category ?? "—")}</td><td>${escapeHtml(row.statement ?? "—")}</td><td class="money">${money(row.debitBalance)}</td><td class="money">${money(row.creditBalance)}</td></tr>`).join("");
	document.querySelector("#totalDebits").textContent = money(summary.trialDebits);
	document.querySelector("#totalCredits").textContent = money(summary.trialCredits);
	document.querySelector("#balanceMessage").textContent = summary.trialBalanced ? `Balanced. Difference: ${money(summary.trialDifference)}.` : `Not balanced. Difference: ${money(summary.trialDifference)}.`;
}

document.querySelector("#generateReport").addEventListener("click", () => generate().catch(error => showError(page.errorBox, error)));
page.bindActions("trial-balance", dates);
