import { getSession, requireSession } from "../auth.js";
import { initializeLayout } from "../layout.js";
import { journalApi } from "../journal-api.js";
requireSession();
initializeLayout("journals");
const user = getSession(), body = document.querySelector("#journalsBody"), errorBox = document.querySelector("#journalListError");
let status = "";
const money = v => `$${Number(v ?? 0).toLocaleString("en-US", { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;
if (user?.role === "ADMIN")
	document.querySelector("#createJournalLink").classList.add("hidden");
async function load() {
	errorBox.classList.add("hidden");
	try {
		const rows = await journalApi.getJournals({
			status, from: document.querySelector("#journalFrom").value, to: document.querySelector("#journalTo").value, accountName: document.querySelector("#journalAccount").value, amount: document.querySelector("#journalAmount").value, limit: 100, offset: 0
		});
		body.innerHTML = rows.length ? rows.map(r => `<tr><td>#${r.id}</td><td>${r.entryDate || "—"}</td><td>${r.description || "—"}</td><td><span class="journal-status ${r.status}">${r.status}</span></td><td>${r.lineCount}</td><td>${money(r.totalDebits)}</td><td>${money(r.totalCredits)}</td><td>${r.balanced ? "Yes" : "No"}</td><td><a class="btn btn-secondary btn-sm" href="journal-detail.html?id=${r.id}">View</a></td></tr>`).join("") : '<tr><td colspan="9"><div class="empty-state">No journal entries match these filters.</div></td></tr>';
	}
	catch (e) {
		errorBox.textContent = e.message || "Unable to load journal entries.";
		errorBox.classList.remove("hidden");
	}
}
document.querySelector(".journal-tabs").addEventListener("click", e => {
	if (!e.target.matches("[data-status]"))
		return;
	status = e.target.dataset.status;
	document.querySelectorAll("[data-status]").forEach(b => b.classList.remove("active"));
	e.target.classList.add("active");
	load();
});
document.querySelector("#applyJournalFilters").addEventListener("click", load);
document.querySelector("#clearJournalFilters").addEventListener("click", () => {
	["#journalFrom", "#journalTo", "#journalAccount", "#journalAmount"].forEach(s => document.querySelector(s).value = "");
	status = "";
	load();
});
load();
