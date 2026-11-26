import { api } from "../api.js";
import { requireSession } from "../auth.js";
import { initializeLayout } from "../layout.js";
import { setAlert } from "../validation.js";
import { initializeSortableTable } from "../sortable-table.js";
requireSession();
initializeLayout("accounts");
const alertBox = document.querySelector("#alert");
const body = document.querySelector("#reportBody");
const total = document.querySelector("#reportTotals");
const reportSorter = initializeSortableTable(document.querySelector("#accountReportTable"));
let currentRows = [];
const q = document.querySelector("#reportSearch");
const cat = document.querySelector("#reportCategory");
const sub = document.querySelector("#reportSubcategory");
const active = document.querySelector("#reportActive");
const min = document.querySelector("#reportMinBalance");
const max = document.querySelector("#reportMaxBalance");
const money = value => Number(value ?? 0).toLocaleString("en-US", {
	minimumFractionDigits: 2,
	maximumFractionDigits: 2
});
const escapeHtml = value => String(value ?? "")
	.replaceAll("&", "&amp;")
	.replaceAll("<", "&lt;")
	.replaceAll(">", "&gt;")
	.replaceAll('"', "&quot;")
	.replaceAll("'", "&#039;");
const label = (item, type) => type === "category"
	? item.categoryName ?? item.category_name ?? item.name ?? item.category ?? ""
	: item.subcategoryName ?? item.subcategory_name ?? item.name ?? item.subcategory ?? "";
async function initFilters() {
	const [categories, subcategories] = await Promise.all([
		api.getAccountCategories(),
		api.getAccountSubcategories()
	]);
	cat.innerHTML =
		'<option value="">Category: All</option>' +
			categories
				.map(item => `<option value="${label(item, "category")}">${label(item, "category")}</option>`)
				.join("");
	sub.innerHTML =
		'<option value="">Subcategory: All</option>' +
			subcategories
				.map(item => `<option value="${label(item, "subcategory")}">${label(item, "subcategory")}</option>`)
				.join("");
}
async function load() {
	try {
		const rows = await api.getAccounts({
			q: q.value.trim(),
			category: cat.value,
			subcategory: sub.value,
			active: active.value,
			minBalance: min.value,
			maxBalance: max.value
		});
		currentRows = rows;
		body.innerHTML = rows
			.map(account => `
				<tr>
					<td><a class="account-ledger-link" href="ledger.html?id=${encodeURIComponent(account.accountId)}">${escapeHtml(account.accountNumber ?? "—")}</a></td>
					<td>
						<a class="account-ledger-link" href="ledger.html?id=${encodeURIComponent(account.accountId)}">
							${escapeHtml(account.accountName ?? "—")}
						</a>
					</td>
					<td>${escapeHtml(account.category ?? "—")}</td>
					<td>${escapeHtml(account.subcategory ?? "—")}</td>
					<td>${escapeHtml(account.normalSide ?? "—")}</td>
					<td>$${money(account.debit)}</td>
					<td>$${money(account.credit)}</td>
					<td>$${money(account.balance)}</td>
					<td>${account.active ? "ACTIVE" : "INACTIVE"}</td>
				</tr>
			`)
			.join("");
		if (!rows.length) {
			body.innerHTML = `
				<tr>
					<td colspan="9">
						<div class="empty-state">No accounts match the selected filters.</div>
					</td>
				</tr>
			`;
		}
		total.textContent = rows.length;
		document.querySelector("#reportActiveCount").textContent = rows.filter(row => row.active).length;
		document.querySelector("#reportInactiveCount").textContent = rows.filter(row => !row.active).length;
		document.querySelector("#reportCategoryCount").textContent = new Set(rows.map(row => row.category).filter(Boolean)).size;
		reportSorter.refresh();
	}
	catch (error) {
		setAlert(alertBox, error.message || "Unable to load account report.");
	}
}
let timer;
q.addEventListener("input", () => {
	clearTimeout(timer);
	timer = setTimeout(load, 250);
});
[cat, sub, active, min, max].forEach(element => {
	element.addEventListener("change", load);
});
document.querySelector("#clearReportFilters")?.addEventListener("click", () => {
	q.value = "";
	cat.value = "";
	sub.value = "";
	active.value = "";
	min.value = "";
	max.value = "";
	load();
});
function reportWindow(printAfterOpen = false) {
	const popup = window.open("", "_blank");
	if (!popup) {
		setAlert(alertBox, "Your browser blocked the report preview. Allow pop-ups for Big Buckz.");
		return;
	}
	const generated = new Date().toLocaleString();
	const filterText = [
		q.value.trim() ? `Search: ${q.value.trim()}` : "",
		cat.value ? `Category: ${cat.value}` : "",
		sub.value ? `Subcategory: ${sub.value}` : "",
		active.value ? `Status: ${active.value === "true" ? "Active" : "Inactive"}` : "",
		min.value ? `Minimum balance: $${money(min.value)}` : "",
		max.value ? `Maximum balance: $${money(max.value)}` : ""
	].filter(Boolean).join(" | ") || "All accounts";
	const rows = currentRows.map(account => `
		<tr>
			<td>${escapeHtml(account.accountNumber ?? "—")}</td>
			<td>${escapeHtml(account.accountName ?? "—")}</td>
			<td>${escapeHtml(account.category ?? "—")}</td>
			<td>${escapeHtml(account.subcategory ?? "—")}</td>
			<td>${escapeHtml(account.normalSide ?? "—")}</td>
			<td class="money">$${money(account.debit)}</td>
			<td class="money">$${money(account.credit)}</td>
			<td class="money">$${money(account.balance)}</td>
			<td>${account.active ? "ACTIVE" : "INACTIVE"}</td>
		</tr>`).join("");
	popup.document.write(`<!doctype html><html><head><title>Big Buckz — Chart of Accounts Report</title><style>
		body{font:14px Arial,sans-serif;color:#111;margin:32px}h1{margin:0 0 6px;font-size:22px}p{margin:4px 0 18px;color:#555}
		table{width:100%;border-collapse:collapse;margin-top:18px}th,td{padding:8px 7px;border-bottom:1px solid #ccc;text-align:left}
		th{background:#f2f2f2}.money{text-align:right;font-variant-numeric:tabular-nums}
		.meta{display:flex;justify-content:space-between;gap:20px;font-size:12px;color:#555}
		@media print{body{margin:0}@page{margin:15mm}}
	</style></head><body>
		<h1>Chart of Accounts Report</h1>
		<div class="meta"><span>${escapeHtml(filterText)}</span><span>Generated ${escapeHtml(generated)}</span></div>
		<p>${currentRows.length} account${currentRows.length === 1 ? "" : "s"} shown</p>
		<table><thead><tr><th>Number</th><th>Account Name</th><th>Category</th><th>Subcategory</th><th>Normal Side</th><th>Debit</th><th>Credit</th><th>Balance</th><th>Status</th></tr></thead><tbody>${rows}</tbody></table>
	</body></html>`);
	popup.document.close();
	if (printAfterOpen) setTimeout(() => popup.print(), 250);
}
document.querySelector("#previewReport").addEventListener("click", () => reportWindow(false));
document.querySelector("#printReport").addEventListener("click", () => reportWindow(true));
(async () => {
	try {
		await initFilters();
		await load();
	}
	catch (error) {
		setAlert(alertBox, error.message || "Unable to initialize account report.");
	}
})();
