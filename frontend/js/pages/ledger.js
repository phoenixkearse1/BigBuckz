import { journalReference } from "../journal-reference.js";
import { requireSession } from "../auth.js";
import { initializeLayout } from "../layout.js";
import { journalApi } from "../journal-api.js";
requireSession();
initializeLayout("accounts");
const id = new URLSearchParams(location.search).get("id"), errorBox = document.querySelector("#ledgerError"), body = document.querySelector("#ledgerBody"), loadMore = document.querySelector("#loadMoreLedger");
let rows = [], offset = 0;
const money = v => `$${Number(v ?? 0).toLocaleString("en-US", { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;
function filters() {
	return {
		from: document.querySelector("#ledgerFrom").value, to: document.querySelector("#ledgerTo").value, accountName: document.querySelector("#ledgerAccountSearch").value, amount: document.querySelector("#ledgerAmount").value, limit: 100, offset
	};
}
function render() {
	body.innerHTML = rows.length ? rows.map(e => {
		const p = e.posting;
		return `<tr><td>${p.transactionDate || "—"}</td><td>${p.description || ""}</td><td><a href="journal-detail.html?id=${p.postReference}">${journalReference(p.postReference)}</a></td><td>${Number(p.debit || 0) ? money(p.debit) : ""}</td><td>${Number(p.credit || 0) ? money(p.credit) : ""}</td><td>${money(e.balance)}</td></tr>`;
	}).join("") : '<tr><td colspan="6"><div class="empty-state">No ledger entries match these filters.</div></td></tr>';
	const debitTotal = rows.reduce((sum, entry) => sum + Number(entry.posting?.debit || 0), 0);
	const creditTotal = rows.reduce((sum, entry) => sum + Number(entry.posting?.credit || 0), 0);
	document.querySelector("#ledgerDebitTotal").textContent = money(debitTotal);
	document.querySelector("#ledgerCreditTotal").textContent = money(creditTotal);
	document.querySelector("#ledgerEndingBalance").textContent = rows.length ? money(rows.at(-1).balance) : money(0);
}
async function load(reset = true) {
	if (!id) {
		errorBox.textContent = "No account was selected.";
		errorBox.classList.remove("hidden");
		return;
	}
	if (reset) {
		rows = [];
		offset = 0;
	}
	try {
		const r = await journalApi.getLedger(id, filters());
		errorBox.classList.add("hidden");
		document.querySelector("#ledgerAccountName").textContent = r.account.accountName;
		document.querySelector("#ledgerAccountNumber").textContent = r.account.accountNumber;
		document.querySelector("#ledgerNormalSide").textContent = r.account.normalSide;
		document.querySelector("#ledgerInitialBalance").textContent = money(r.account.initialBalance);
		const detailsHref = `account-details.html?id=${encodeURIComponent(r.account.id)}`;
		document.querySelector("#detailsLink").href = detailsHref;
		document.querySelector("#ledgerAccountName").href = detailsHref;
		document.querySelector("#ledgerAccountNumber").href = detailsHref;
		rows.push(...r.entries);
		render();
		loadMore.classList.toggle("hidden", !r.hasMore);
		loadMore.dataset.nextOffset = r.nextOffset ?? "";
	}
	catch (e) {
		errorBox.textContent = e.message || "Unable to load ledger.";
		errorBox.classList.remove("hidden");
	}
}
document.querySelector("#applyLedgerFilters").addEventListener("click", () => load(true));
document.querySelector("#clearLedgerFilters").addEventListener("click", () => {
	["#ledgerFrom", "#ledgerTo", "#ledgerAccountSearch", "#ledgerAmount"].forEach(s => document.querySelector(s).value = "");
	load(true);
});
loadMore.addEventListener("click", () => {
	offset = Number(loadMore.dataset.nextOffset || 0);
	load(false);
});
document.getElementById("ledgerFrom").value = "2010-04-01";
document.getElementById("ledgerTo").value = "2010-04-30";
load(true);
