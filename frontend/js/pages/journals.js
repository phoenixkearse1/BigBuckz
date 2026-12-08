import { journalReference } from "../journal-reference.js";
import { api } from "../api.js";
import { requestConfirmation } from "../confirm-dialog.js";
import { getSession, requireSession } from "../auth.js";
import { initializeLayout } from "../layout.js";
import { journalApi } from "../journal-api.js";
import { initializeSortableTable } from "../sortable-table.js";

requireSession();
initializeLayout("journals");

const user = getSession();
const body = document.querySelector("#journalsBody");
const errorBox = document.querySelector("#journalListError");
const journalSorter = initializeSortableTable(document.querySelector(".journal-register-table"));
let status = new URLSearchParams(window.location.search).get("status") === "DRAFT" ? "DRAFT" : "";
document.querySelectorAll(".journal-tabs [data-status]").forEach(button => {
	button.classList.toggle("active", button.dataset.status === status);
});
let currentRows = [];
let accountLinks = new Map();

const escapeHtml = value => String(value ?? "").replace(/[&<>"']/g, character => ({
	"&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
})[character]);
const accountGroups = r => r.accounts || { DEBIT: [], CREDIT: [] };
const accountText = (r, side) => (accountGroups(r)[side] || []).join("; ");
const accountHtml = (r, side) => (accountGroups(r)[side] || []).map(display => {
	const accountId = accountLinks.get(display);
	const safe = escapeHtml(display);
	return accountId
		? `<a class="journal-account-link" href="ledger.html?id=${encodeURIComponent(accountId)}">${safe}</a>`
		: safe;
}).join("; ");
const money = v => `$${Number(v ?? 0).toLocaleString("en-US", { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;
const numberValue = selector => {
	const raw = document.querySelector(selector).value;
	return raw === "" ? null : Number(raw);
};

if (user?.role === "ADMIN")
	document.querySelector("#createJournalLink").classList.add("hidden");

function applyLocalFilters(rows) {
	const description = document.querySelector("#journalDescription").value.trim().toLowerCase();
	const journalId = numberValue("#journalId");
	const minTotal = numberValue("#journalMinTotal");
	const maxTotal = numberValue("#journalMaxTotal");

	return rows.filter(r => {
		const debit = Number(r.totalDebits ?? 0);
		const credit = Number(r.totalCredits ?? 0);
		const entryTotal = Math.max(debit, credit);

		if (description && !String(r.description || "").toLowerCase().includes(description)) return false;
		if (journalId !== null && Number(r.id) !== journalId) return false;
		if (minTotal !== null && entryTotal < minTotal) return false;
		if (maxTotal !== null && entryTotal > maxTotal) return false;

		return true;
	});
}

function updateSummary(rows) {
	const debits = rows.reduce((sum, r) => sum + Number(r.totalDebits ?? 0), 0);
	const credits = rows.reduce((sum, r) => sum + Number(r.totalCredits ?? 0), 0);
	document.querySelector("#summaryEntries").textContent = rows.length;
	document.querySelector("#summaryDebits").textContent = money(debits);
	document.querySelector("#summaryCredits").textContent = money(credits);
	document.querySelector("#summaryPending").textContent = rows.filter(r => r.status === "PENDING").length;
	document.querySelector("#summaryRejected").textContent = rows.filter(r => r.status === "REJECTED").length;
}

function render(rows) {
	currentRows = rows;
	updateSummary(rows);
	body.innerHTML = rows.length ? rows.map(r => `<tr>
		<td><a class="journal-entry-link" href="journal-detail.html?id=${r.id}">${escapeHtml(journalReference(r.id))}</a></td>
		<td>${escapeHtml(r.description || "—")}</td>
		<td>${r.entryDate || "—"}</td>
		<td>${accountHtml(r, "DEBIT") || "—"}</td>
		<td class="journal-credit-summary">${accountHtml(r, "CREDIT") || "—"}</td>
		<td><span class="journal-status ${r.status}">${r.status}</span></td>
		<td>${r.lineCount}</td>
		<td>${money(r.totalDebits)}</td>
		<td>${money(r.totalCredits)}</td>
		<td>${r.balanced ? "Yes" : "No"}</td>
		<td>${r.postedAt ? "Yes" : "No"}</td>
		<td>
			<div class="journal-row-actions">
				<a class="btn btn-secondary btn-sm" href="journal-detail.html?id=${r.id}">${r.status === "PENDING" && user?.role === "MANAGER" ? "Review" : "View"}</a>
				${["DRAFT", "REJECTED"].includes(r.status) && user?.role !== "ADMIN" && Number(user?.userId) === Number(r.createdByUserId)
					? `<a class="btn btn-primary btn-sm" href="journal-entry.html?id=${r.id}">${r.status === "DRAFT" ? "Edit / Submit" : "Correct / Resubmit"}</a>`
					: ""}
				${r.status === "DRAFT" && user?.role !== "ADMIN" && Number(user?.userId) === Number(r.createdByUserId)
					? `<button type="button" class="btn btn-secondary btn-sm" data-delete-draft="${r.id}" title="Permanently delete this draft">Delete Draft</button>`
					: ""}
			</div>
		</td>
	</tr>`).join("") : '<tr><td colspan="12"><div class="empty-state">No journal entries match these report filters.</div></td></tr>';
	journalSorter.refresh();
}

function notifyDraftAction(message, isError = false) {
    const notice = document.querySelector("#journalActionNotice");
    notice.textContent = message;
    notice.classList.toggle("journal-notice-error", isError);
    notice.classList.toggle("journal-notice-success", !isError);
    notice.classList.remove("hidden");
}

body.addEventListener("click", async event => {
    const button = event.target.closest("[data-delete-draft]");
    if (!button) return;
    const id = Number(button.dataset.deleteDraft);
    const draft = currentRows.find(row => Number(row.id) === id);
    if (!draft || draft.status !== "DRAFT") {
        notifyDraftAction("This entry is no longer an eligible draft. Refresh the report.", true);
        return;
    }
    if (Number(draft.createdByUserId) !== Number(user?.userId)) {
        notifyDraftAction("Only the accountant or manager who created this draft can delete it.", true);
        return;
    }
    if (!(await requestConfirmation({ title: "Delete draft?", message: `Delete draft #${id} permanently? Its journal lines will also be deleted. This cannot be undone.`, confirmLabel: "Delete Draft", destructive: true }))) return;

    button.disabled = true;
    const original = button.textContent;
    button.textContent = "Deleting…";
    errorBox.classList.add("hidden");
    try {
        await journalApi.deleteDraft(id);
        await load();
        notifyDraftAction(`Draft #${id} was deleted successfully.`);
    } catch (error) {
        let message = error.message || "Unable to delete draft.";
        if (error.status === 403) message = "Permission denied: only the draft's creator can delete it.";
        else if (error.status === 404) message = "Delete endpoint not found. Confirm the backend deployment includes the draft-delete API.";
        else if (error.status === 409) message = "Draft deletion was blocked. Check for attachments or related records.";
        else if (error.status >= 500) message = "The server could not delete the draft. Verify that the Supabase delete_draft_journal_migration.sql migration was run. Details: " + message;
        notifyDraftAction(message, true);
        button.disabled = false;
        button.textContent = original;
    }
});

async function load() {
	errorBox.classList.add("hidden");
	try {
		const [rows, accounts] = await Promise.all([
			journalApi.getJournals({
				status,
				from: document.querySelector("#journalFrom").value,
				to: document.querySelector("#journalTo").value,
				accountName: document.querySelector("#journalAccount").value,
				amount: document.querySelector("#journalAmount").value,
				limit: 500,
				offset: 0
			}),
			api.getAccounts({})
		]);
		accountLinks = new Map(accounts.map(account => [
			`${account.accountNumber} — ${account.accountName}`,
			account.accountId
		]));
		const filteredRows = applyLocalFilters(rows);
		if (filteredRows.length) {
			const summaries = await journalApi.getAccountSummaries(filteredRows.map(r => r.id));
			filteredRows.forEach(r => { r.accounts = summaries[String(r.id)] || { DEBIT: [], CREDIT: [] }; });
		}
		render(filteredRows);
	} catch (e) {
		errorBox.textContent = e.message || "Unable to load journal entries.";
		errorBox.classList.remove("hidden");
	}
}

function csvEscape(value) {
	const text = String(value ?? "");
	return /[",\n]/.test(text) ? `"${text.replaceAll('"', '""')}"` : text;
}

function reportRows() {
	return currentRows.map(r => ({
		"Journal ID": r.id,
		"Entry Date": r.entryDate || "",
		"Description": r.description || "",
		"Debit Accounts": accountText(r, "DEBIT"),
		"Credit Accounts": accountText(r, "CREDIT"),
		"Status": r.status || "",
		"Line Count": r.lineCount ?? 0,
		"Total Debits": Number(r.totalDebits ?? 0).toFixed(2),
		"Total Credits": Number(r.totalCredits ?? 0).toFixed(2),
		"Balanced": r.balanced ? "Yes" : "No",
		"Posted": r.postedAt ? "Yes" : "No",
		"Submitted At": r.submittedAt || "",
		"Reviewed At": r.reviewedAt || "",
		"Posted At": r.postedAt || "",
		"Created By User ID": r.createdByUserId ?? "",
		"Reviewed By User ID": r.reviewedByUserId ?? "",
		"Rejection Comment": r.rejectionComment || ""
	}));
}

function download(name, text, type) {
	const blob = new Blob([text], { type });
	const url = URL.createObjectURL(blob);
	const a = document.createElement("a");
	a.href = url;
	a.download = name;
	document.body.appendChild(a);
	a.click();
	a.remove();
	URL.revokeObjectURL(url);
}

function fileStamp() {
	return new Date().toISOString().slice(0, 10);
}

document.querySelector(".journal-tabs").addEventListener("click", e => {
	if (!e.target.matches("[data-status]")) return;
	status = e.target.dataset.status;
	document.querySelectorAll("[data-status]").forEach(b => b.classList.remove("active"));
	e.target.classList.add("active");
	load();
});

document.querySelector("#applyJournalFilters").addEventListener("click", load);

document.querySelector("#clearJournalFilters").addEventListener("click", () => {
	["#journalFrom", "#journalTo", "#journalAccount", "#journalAmount", "#journalDescription", "#journalId", "#journalMinTotal", "#journalMaxTotal"]
		.forEach(s => document.querySelector(s).value = "");
	status = "";
	document.querySelectorAll("[data-status]").forEach(b => b.classList.toggle("active", !b.dataset.status));
	load();
});

document.querySelector("#downloadJournalCsv").addEventListener("click", () => {
	const rows = reportRows();
	if (!rows.length) return;
	const headers = Object.keys(rows[0]);
	const csv = [headers.join(","), ...rows.map(row => headers.map(h => csvEscape(row[h])).join(","))].join("\n");
	download(`big-buckz-journal-report-${fileStamp()}.csv`, csv, "text/csv;charset=utf-8");
});

document.querySelector("#downloadJournalJson").addEventListener("click", () => {
	download(`big-buckz-journal-report-${fileStamp()}.json`, JSON.stringify(reportRows(), null, 2), "application/json;charset=utf-8");
});

document.querySelector("#printJournalReport").addEventListener("click", () => window.print());

document.getElementById("journalFrom").value = "2010-04-01";
document.getElementById("journalTo").value = "2010-04-30";
load();
