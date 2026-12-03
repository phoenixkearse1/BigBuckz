import { financialReportApi } from "../financial-report-api.js";
import { initializeFinancialReportPage } from "../financial-report-page.js";
import { clearError, money, showError } from "../financial-report-utils.js";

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
	const result = await financialReportApi.getRetainedEarnings(selected.from, selected.to);
	page.setReportHeading(selected);
	page.setContentVisible(true);
	document.querySelector("#beginningRetained").textContent = money(result.beginningRetainedEarnings);
	document.querySelector("#netIncome").textContent = money(result.netIncome);
	document.querySelector("#periodDividends").textContent = money(result.periodDividends);
	document.querySelector("#directReChange").textContent = money(result.directReChange);
	document.querySelector("#directReRow").classList.toggle("hidden", Number(result.directReChange ?? 0) === 0);
	document.querySelector("#endingRetained").textContent = money(result.endingRetainedEarnings);
	document.querySelector("#overviewBeginning").textContent = money(result.beginningRetainedEarnings);
	document.querySelector("#overviewIncome").textContent = money(result.netIncome);
	document.querySelector("#overviewDividends").textContent = money(result.periodDividends);
	document.querySelector("#overviewDirect").textContent = money(result.directReChange);
	const showDirect = Number(result.directReChange ?? 0) !== 0;
	document.querySelector("#overviewDirectOperator").classList.toggle("hidden", !showDirect);
	document.querySelector("#overviewDirectItem").classList.toggle("hidden", !showDirect);
	document.querySelector("#overviewEnding").textContent = money(result.endingRetainedEarnings);
	document.querySelector("#retainedPeriod").textContent = `${selected.from} through ${selected.to}`;
}

document.querySelector("#generateReport").addEventListener("click", () => generate().catch(error => showError(page.errorBox, error)));
page.bindActions("retained-earnings", dates);
