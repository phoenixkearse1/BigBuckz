import { financialReportApi } from "../financial-report-api.js";
import { initializeFinancialReportPage } from "../financial-report-page.js";
import { clearError, money, showError, escapeHtml, accountLedgerLink, nonZeroReportRows } from "../financial-report-utils.js";

const page = initializeFinancialReportPage();
const asOf = document.querySelector("#asOfDate");
const stage = document.querySelector("#trialBalanceStage");
asOf.value = page.todayLocal();

function dates() {
	if (!asOf.value) throw new Error("Choose an as-of date.");
	return { asOf: asOf.value, stage: stage.value };
}

async function generate() {
	page.ensureManager();
	clearError(page.errorBox);
	const selected = dates();
	const rows = await financialReportApi.getTrialBalance(selected.asOf, selected.stage);
	page.setContentVisible(rows.length > 0, "No trial-balance rows were returned for this date.");
	if (!rows.length) return;
	document.querySelector("#reportRows").innerHTML = nonZeroReportRows(rows, ["debitBalance", "creditBalance"]).map(row => `<tr><td>${accountLedgerLink(row.accountId, row.accountNumber)}</td><td>${accountLedgerLink(row.accountId, row.accountName)}</td><td>${escapeHtml(row.category ?? "—")}</td><td>${escapeHtml(row.statement ?? "—")}</td><td class="money">${money(row.debitBalance)}</td><td class="money">${money(row.creditBalance)}</td></tr>`).join("");
	// Compute totals from the exact stage-specific rows shown on-screen: the
	// generic financial summary intentionally keeps a different API contract.
	const totalDebits = rows.reduce((sum, row) => sum + Number(row.debitBalance || 0), 0);
	const totalCredits = rows.reduce((sum, row) => sum + Number(row.creditBalance || 0), 0);
	const difference = Math.round((totalDebits - totalCredits) * 100) / 100;
	document.querySelector("#totalDebits").textContent = money(totalDebits);
	document.querySelector("#totalCredits").textContent = money(totalCredits);
	document.querySelector("#balanceMessage").textContent = Math.abs(difference) < 0.005
		? `Balanced ${selected.stage === "adjusted" ? "(Adjusted / Pre-closing)" : "(Post-closing)"}. Difference: ${money(0)}.`
		: `Not balanced. Difference: ${money(difference)}.`;
}

document.querySelector("#generateReport").addEventListener("click", () => generate().catch(error => showError(page.errorBox, error)));
page.bindActions("trial-balance", dates);

// Changing the stage never changes journal or ledger data; regenerate only on click.
