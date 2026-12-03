import { financialReportApi } from "../financial-report-api.js";
import { initializeFinancialReportPage } from "../financial-report-page.js";
import { clearError, money, showError, escapeHtml, accountLedgerLink, nonZeroReportRows, summaryBarChart } from "../financial-report-utils.js";

const page = initializeFinancialReportPage();
const from = document.querySelector("#fromDate");
const to = document.querySelector("#toDate");
const today = page.todayLocal();
from.value = `${today.slice(0, 4)}-01-01`;
to.value = today;

function dates() { page.validateRange(from.value, to.value); return { from: from.value, to: to.value }; }

async function generate() {
	page.ensureManager();
	clearError(page.errorBox);
	const selected = dates();
	const [rows, summary] = await Promise.all([financialReportApi.getIncomeStatement(selected.from, selected.to), financialReportApi.getSummary(selected.from, selected.to)]);
	page.setReportHeading(selected);
	page.setContentVisible(rows.length > 0, "No income-statement activity was returned for this period.");
	if (!rows.length) return;
	const visibleRows = nonZeroReportRows(rows, ["periodAmount"]);
	const revenues = visibleRows.filter(row => String(row.category).toLowerCase() === "revenue");
	const expenses = visibleRows.filter(row => String(row.category).toLowerCase() === "expense");
	const rowHtml = row => `<tr><td>${accountLedgerLink(row.accountId, row.accountNumber)}</td><td>${accountLedgerLink(row.accountId, row.accountName)}</td><td>${escapeHtml(row.category ?? "—")}</td><td class="money">${money(row.periodAmount)}</td></tr>`;
	document.querySelector("#reportRows").innerHTML = [
		'<tr class="financial-section-row"><td colspan="4">Revenue</td></tr>',
		...revenues.map(rowHtml),
		`<tr class="financial-subtotal-row"><td colspan="3">Revenue Total</td><td class="money">${money(summary.revenue)}</td></tr>`,
		'<tr class="financial-section-row"><td colspan="4">Expenses</td></tr>',
		...expenses.map(rowHtml),
		`<tr class="financial-subtotal-row"><td colspan="3">Expenses Total</td><td class="money">${money(summary.expenses)}</td></tr>`
	].join("");
	document.querySelector("#summaryRevenue").textContent = money(summary.revenue);
	document.querySelector("#summaryExpenses").textContent = money(summary.expenses);
	document.querySelector("#summaryNetIncome").textContent = money(summary.netIncome);
 document.querySelector("#financialComparison").innerHTML = summaryBarChart([
  {label:"Revenue",amount:summary.revenue,tone:"positive"},{label:"Expenses",amount:summary.expenses,tone:"negative"}
 ]);
}

document.querySelector("#generateReport").addEventListener("click", () => generate().catch(error => showError(page.errorBox, error)));
page.bindActions("income-statement", dates);
