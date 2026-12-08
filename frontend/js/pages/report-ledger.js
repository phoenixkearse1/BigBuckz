import { journalReference } from "../journal-reference.js";
import { api } from "../api.js";
import { requireSession } from "../auth.js";
import { initializeLayout } from "../layout.js";
import { escapeHtml, money, dateTime, reportRequest, exportRows } from "../report-utils.js";
import { initializeSortableTable } from "../sortable-table.js";

requireSession();
initializeLayout("ledger");
const $ = id => document.getElementById(id);
let rows = [], displayed = [], offset = 0, hasMore = false;
const pageSize = 500;
const ledgerSorter = initializeSortableTable(document.querySelector(".accounting-ledger-report-table"));

function filters() {
	return { accountId: $("accountFilter").value, from: $("fromFilter").value, to: $("toFilter").value, offset, limit: pageSize };
}
function render() {
	const text = $("searchFilter").value.trim().toLowerCase();
	displayed = rows.filter(r => !text ||
		[r.accountNumber, r.accountName, r.description, r.journalId, r.ledgerEntryId].some(v => String(v ?? "").toLowerCase().includes(text)));
	$("reportBody").innerHTML = displayed.length ? displayed.map(r => `<tr>
		<td><a class="account-ledger-link" href="ledger.html?id=${encodeURIComponent(r.accountId)}">${escapeHtml(r.accountNumber)}</a></td>
		<td><a href="ledger.html?id=${encodeURIComponent(r.accountId)}">${escapeHtml(r.accountName)}</a></td>
		<td>${escapeHtml(r.transactionDate)}</td>
		<td>${escapeHtml(r.description)}</td><td><a href="journal-detail.html?id=${encodeURIComponent(r.journalId)}">${escapeHtml(journalReference(r.journalId))}</a></td>
		<td class="report-number">${money(r.debit)}</td><td class="report-number">${money(r.credit)}</td><td class="report-number">${money(r.balance)}</td>
		<td>${escapeHtml(dateTime(r.postedAt))}</td>
	</tr>`).join("") : '<tr><td colspan="9">No ledger postings match these filters.</td></tr>';
	ledgerSorter.refresh();
	const d = displayed.reduce((sum, r) => sum + Number(r.debit || 0), 0);
	const c = displayed.reduce((sum, r) => sum + Number(r.credit || 0), 0);
	$("reportDebitTotal").textContent = money(d);
	$("reportCreditTotal").textContent = money(c);
	const oneAccountSelected = Boolean($("accountFilter").value);
	const endingBalance = oneAccountSelected && displayed.length ? Number(displayed.at(-1).balance || 0) : null;
	$("reportEndingBalance").textContent = endingBalance == null ? "—" : money(endingBalance);
	const balanceDetail = oneAccountSelected
		? ` | Last displayed running balance: ${endingBalance == null ? "—" : money(endingBalance)}`
		: ` | Displayed debit/credit difference: ${money(Math.abs(d - c))}`;
	$("summary").textContent = `${displayed.length} displayed posting(s) | Debits: ${money(d)} | Credits: ${money(c)}${balanceDetail}${hasMore ? " | More available" : ""}`;
	$("more").classList.toggle("hidden", !hasMore);
}
async function load(reset = true) {
	if (reset) { offset = 0; rows = []; }
	$("reportError").classList.add("hidden");
	try {
		const page = await reportRequest("/api/reports/ledger", filters());
		rows.push(...page); offset += page.length; hasMore = page.length === pageSize;
		render();
	} catch(e) { $("reportError").textContent = e.message; $("reportError").classList.remove("hidden"); }
}
async function init() {
	try {
		const accounts = await api.getAccounts({});
		const options = accounts.map(a => `<option value="${escapeHtml(a.accountId)}">${escapeHtml(a.accountNumber)} — ${escapeHtml(a.accountName)}</option>`).join("");
		$("accountFilter").insertAdjacentHTML("beforeend", options);
	} catch(e) { $("reportError").textContent = "Unable to load accounts: " + e.message; $("reportError").classList.remove("hidden"); }
	await load();
}
$("apply").addEventListener("click", () => load(true));
$("more").addEventListener("click", () => load(false));
$("searchFilter").addEventListener("input", render);
$("clear").addEventListener("click", () => {
	["accountFilter","fromFilter","toFilter","searchFilter"].forEach(id => $(id).value = "");
	load(true);
});
const exported = () => displayed.map(r => ({
	"Date":r.transactionDate, "Account Number":r.accountNumber,"Account Name":r.accountName,
	"Description":r.description, "Debit":r.debit,"Credit":r.credit,
	"Running Balance":r.balance,"Journal Reference":r.journalId,"Posted At":r.postedAt
}));
$("csv").addEventListener("click", () => exportRows(exported(), "bigbuckz-general-ledger", "csv"));
$("json").addEventListener("click", () => exportRows(exported(), "bigbuckz-general-ledger", "json"));
$("print").addEventListener("click", () => window.print());
document.getElementById("fromFilter").value = "2010-04-01";
document.getElementById("toFilter").value = "2010-04-30";
init();
