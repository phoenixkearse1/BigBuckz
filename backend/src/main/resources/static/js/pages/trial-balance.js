import { financialReportApi } from "../financial-report-api.js";
import { initializeFinancialReportPage } from "../financial-report-page.js";
import { clearError, money, showError, escapeHtml, accountLedgerLink } from "../financial-report-utils.js";

const page = initializeFinancialReportPage();
const asOf = document.querySelector("#asOfDate");
const reportType = document.querySelector("#trialBalanceType");
const displayMoney = value => Number(value ?? 0) === 0 ? "" : money(value);
asOf.value = page.todayLocal();
if (new URLSearchParams(location.search).get("type") === "post-closing") {
	reportType.value = "post-closing-trial-balance";
}
function trialBalanceTitle(type) {
	return type === "post-closing-trial-balance" ? "Post-Closing Trial Balance" : "Trial Balance";
}
function updateHeading() {
	document.querySelector("#trialBalanceHeading").textContent = trialBalanceTitle(reportType.value);
}
updateHeading();

function dates() {
	if (!asOf.value) throw new Error("Choose an as-of date.");
	return { asOf: asOf.value };
}

async function generate() {
	page.ensureManager();
	clearError(page.errorBox);
	const selected = dates();
	const selectedType = reportType.value;
	page.setContentVisible(false, "No report generated for the selected date.");
	let rows, summary;
	if (selectedType === "post-closing-trial-balance") {
		const report = await financialReportApi.getPostClosingTrialBalance(selected.asOf);
		rows = report.rows;
		summary = { trialDebits: report.totalDebits, trialCredits: report.totalCredits,
			trialDifference: report.difference, trialBalanced: report.balanced };
	} else {
		[rows, summary] = await Promise.all([
			financialReportApi.getTrialBalance(selected.asOf),
			financialReportApi.getSummary(selected.asOf, selected.asOf)
		]);
	}
	if (selectedType !== reportType.value) return;
	page.setReportHeading(selected, trialBalanceTitle(selectedType));
	page.setContentVisible(rows.length > 0, "No trial-balance rows were returned for this date.");
	if (!rows.length) return;
	document.querySelector("#reportRows").innerHTML = rows.filter(row =>
		(row.category === "Equity" && row.statement === "RE") || Number(row.debitBalance) !== 0 || Number(row.creditBalance) !== 0
	).map(row => `<tr><td>${accountLedgerLink(row.accountId, row.accountNumber)}</td><td>${accountLedgerLink(row.accountId, row.accountName)}</td><td>${escapeHtml(row.category ?? "—")}</td><td>${escapeHtml(row.statement ?? "—")}</td><td class="money">${displayMoney(row.debitBalance)}</td><td class="money">${displayMoney(row.creditBalance)}</td></tr>`).join("");
	document.querySelector("#totalDebits").textContent = displayMoney(summary.trialDebits);
	document.querySelector("#totalCredits").textContent = displayMoney(summary.trialCredits);
	const debitTotal = Math.max(0, Number(summary.trialDebits ?? 0));
	const creditTotal = Math.max(0, Number(summary.trialCredits ?? 0));
	const combined = debitTotal + creditTotal;
	const debitShare = combined > 0 ? debitTotal / combined * 100 : 50;
	const creditShare = combined > 0 ? creditTotal / combined * 100 : 50;
	document.querySelector("#debitBar").style.width = `${debitShare.toFixed(2)}%`;
	document.querySelector("#creditBar").style.width = `${creditShare.toFixed(2)}%`;
	document.querySelector("#debitBarAmount").textContent = money(debitTotal);
	document.querySelector("#creditBarAmount").textContent = money(creditTotal);
	document.querySelector(".trial-balance-bar").setAttribute("aria-label", `Debit ${money(debitTotal)}, Credit ${money(creditTotal)}`);
	document.querySelector("#balanceMessage").textContent = summary.trialBalanced ? `Balanced. Difference: ${money(summary.trialDifference)}.` : `Not balanced. Difference: ${money(summary.trialDifference)}.`;
}

document.querySelector("#generateReport").addEventListener("click", () => generate().catch(error => showError(page.errorBox, error)));
reportType.addEventListener("change", () => {
	updateHeading();
	page.setContentVisible(false, "Choose a date and generate the selected report.");
});
page.bindActions(() => reportType.value, dates);
