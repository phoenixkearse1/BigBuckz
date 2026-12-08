import { getSession, requireSession } from "../auth.js";
import { initializeLayout } from "../layout.js";
import { journalApi } from "../journal-api.js";
import { escapeHtml } from "../financial-report-utils.js";

requireSession();
initializeLayout("journals");
const user = getSession();
const body = document.querySelector("#adjustmentsBody");
const errorBox = document.querySelector("#adjustmentError");
let status = "";
const money = value => `$${Number(value ?? 0).toLocaleString("en-US", { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;

function render(rows) {
	body.innerHTML = rows.length ? rows.map(row => `<tr><td><a href="journal-detail.html?id=${encodeURIComponent(row.id)}">#${escapeHtml(row.id)}</a></td><td>${escapeHtml(row.description || "—")}</td><td>${escapeHtml(row.entryDate || "—")}</td><td><span class="journal-status ${escapeHtml(row.status)}">${escapeHtml(row.status)}</span></td><td>${row.lineCount ?? 0}</td><td class="money">${money(row.totalDebits)}</td><td class="money">${money(row.totalCredits)}</td><td>${row.balanced ? "Yes" : "No"}</td><td><a class="btn btn-secondary btn-sm" href="journal-detail.html?id=${encodeURIComponent(row.id)}">View</a>${row.status === "DRAFT" && Number(row.createdByUserId) === Number(user?.userId) ? ` <a class="btn btn-primary btn-sm" href="adjusting-entry.html?id=${encodeURIComponent(row.id)}">Edit</a>` : ""}</td></tr>`).join("") : '<tr><td colspan="9"><div class="empty-state">No adjusting entries match these filters.</div></td></tr>';
}

async function load() {
	errorBox.classList.add("hidden");
	try {
		const rows = await journalApi.getAdjustments({ status, from: document.querySelector("#adjustmentFrom").value, to: document.querySelector("#adjustmentTo").value, accountName: document.querySelector("#adjustmentAccount").value.trim(), amount: document.querySelector("#adjustmentAmount").value.trim() });
		render(rows);
	} catch (error) { errorBox.textContent = error.message; errorBox.classList.remove("hidden"); }
}

document.querySelectorAll("[data-status]").forEach(button => button.addEventListener("click", () => { status = button.dataset.status || ""; document.querySelectorAll("[data-status]").forEach(item => item.classList.toggle("active", item === button)); load(); }));
document.querySelector("#applyAdjustmentFilters").addEventListener("click", load);
document.querySelector("#clearAdjustmentFilters").addEventListener("click", () => { status = ""; ["#adjustmentFrom", "#adjustmentTo", "#adjustmentAccount", "#adjustmentAmount"].forEach(selector => document.querySelector(selector).value = ""); document.querySelectorAll("[data-status]").forEach(button => button.classList.toggle("active", button.dataset.status === "")); load(); });
if (user?.role === "ADMIN") document.querySelector("#createAdjustmentLink").classList.add("hidden");
document.getElementById("adjustmentFrom").value = "2010-04-01";
document.getElementById("adjustmentTo").value = "2010-04-30";
load();
