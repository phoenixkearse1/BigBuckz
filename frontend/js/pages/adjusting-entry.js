import { previewAttachment } from "../attachment-preview.js";
import { api } from "../api.js";
import { requestConfirmation } from "../confirm-dialog.js";
import { getSession, requireSession } from "../auth.js";
import { initializeLayout } from "../layout.js";
import { journalApi } from "../journal-api.js";
import { escapeHtml } from "../financial-report-utils.js";

requireSession();
initializeLayout("journals");
const user = getSession();
let journalId = new URLSearchParams(location.search).get("id");
let detail = null;
let accounts = [];
let editingLineId = null;
let sourceDocumentCount = 0;
const errorBox = document.querySelector("#adjustmentError");
const successBox = document.querySelector("#adjustmentSuccess");
const canCreate = ["MANAGER", "ACCOUNTANT"].includes(user?.role);
const money = value => `$${Number(value ?? 0).toLocaleString("en-US", { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;

function showError(error) { errorBox.textContent = error?.message || "Unable to complete the request."; errorBox.classList.remove("hidden"); successBox.classList.add("hidden"); }
function showSuccess(message) { successBox.textContent = message; successBox.classList.remove("hidden"); errorBox.classList.add("hidden"); }
function own() { return detail?.journal && Number(detail.journal.createdByUserId) === Number(user?.userId); }
function editable() { return ["DRAFT", "REJECTED"].includes(detail?.journal?.status); }
function accountDisplay(account) { return `${account.accountNumber} — ${account.accountName}`; }
function resolveAccount(value) { const normalized = value.trim().toLowerCase().replace(/ \(used in line #[0-9]+\)$/i, ""); return accounts.find(account => accountDisplay(account).toLowerCase() === normalized || String(account.accountId) === normalized || String(account.accountNumber) === normalized); }
function accountName(id) { const account = accounts.find(item => Number(item.accountId) === Number(id)); return account ? accountDisplay(account) : `Account ID ${id}`; }
function nextLineNumber() { return Math.max(0, ...(detail?.lines || []).map(line => Number(line.lineNumber) || 0)) + 1; }

function usedAccountLines() {
	return new Map((detail?.lines || [])
		.filter(line => Number(line.id) !== Number(editingLineId))
		.map(line => [Number(line.accountId), Number(line.lineNumber)]));
}
function refreshAccountOptions() {
	const used = usedAccountLines();
	document.querySelector("#accountOptions").innerHTML = accounts
		.filter(account => !used.has(Number(account.accountId)))
		.map(account => `<option value="${escapeHtml(accountDisplay(account))}"></option>`).join("");
	const notice = document.querySelector("#usedAccountNotice");
	if (notice) {
		const entries = [...used.entries()].map(([accountId, lineNumber]) => `${accountName(accountId)} is used in line #${lineNumber}`);
		notice.textContent = entries.length ? entries.join(" • ") : "";
		notice.classList.toggle("hidden", !entries.length);
	}
}
async function loadAccounts() {
	accounts = await api.getAccounts({ active: "true" });
	refreshAccountOptions();
}

function render() {
	const journal = detail?.journal;
	const lines = detail?.lines || [];
	const ordered = [...lines.filter(line => line.side === "DEBIT"), ...lines.filter(line => line.side === "CREDIT")];
	const canEdit = Boolean(journal && own() && editable());
	document.querySelector("#adjustmentHeading").textContent = journal ? `Adjusting Entry #${journal.id}` : "Create Adjusting Entry";
	document.querySelector("#draftStatus").textContent = journal ? `Status: ${journal.status}` : "Draft has not been created.";
	if (journal) { document.querySelector("#entryDate").value = journal.entryDate || ""; document.querySelector("#adjustmentDescription").value = journal.description || ""; }
	document.querySelector("#lineSection").disabled = !canEdit;
	document.querySelector("#attachmentFiles").disabled = !canEdit;
	document.querySelector("#uploadAttachments").disabled = !canEdit;
	document.querySelector("#resetAdjustment").disabled = !(canEdit && journal?.status === "DRAFT");
	document.querySelector("#adjustmentLines").innerHTML = ordered.length ? ordered.map(line => `<tr class="${line.side === "CREDIT" ? "journal-credit-row" : "journal-debit-row"}"><td>${escapeHtml(line.lineNumber)}</td><td><a class="account-ledger-link" href="ledger.html?id=${encodeURIComponent(line.accountId)}">${escapeHtml(accountName(line.accountId))}</a></td><td>${escapeHtml(line.description || "—")}</td><td class="money">${line.side === "DEBIT" ? money(line.amount) : ""}</td><td class="money">${line.side === "CREDIT" ? money(line.amount) : ""}</td><td>${canEdit ? `<button class="btn btn-secondary btn-sm" data-edit-line="${line.id}" type="button">Edit</button> <button class="btn btn-danger btn-sm" data-delete-line="${line.id}" type="button">Remove</button>` : "—"}</td></tr>`).join("") : '<tr><td colspan="6"><div class="empty-state">No adjusting-entry lines yet.</div></td></tr>';
	document.querySelector("#debitTotal").textContent = money(journal?.totalDebits);
	document.querySelector("#creditTotal").textContent = money(journal?.totalCredits);
	const hasDebit = lines.some(line => line.side === "DEBIT");
	const hasCredit = lines.some(line => line.side === "CREDIT");
	const valid = Boolean(journal?.balanced) && hasDebit && hasCredit;
	document.querySelector("#balanceState").textContent = valid ? "Balanced" : "Not balanced";
	document.querySelector("#submitAdjustment").disabled = !(canEdit && valid && sourceDocumentCount > 0);
	const requiredNote = document.querySelector("#sourceDocumentRequired");
	if (requiredNote) requiredNote.textContent = canEdit && sourceDocumentCount === 0 ? "Required: upload at least one source document before submission." : "";
	refreshAccountOptions();
}

async function loadAttachments() {
	sourceDocumentCount = 0;
	document.querySelector("#submitAdjustment").disabled = true;
	const list = document.querySelector("#attachmentList");
	if (!journalId) { list.innerHTML = '<div class="muted">Save the draft before uploading supporting documents.</div>'; return; }
	const items = await journalApi.getAttachments(journalId);
	sourceDocumentCount = items.filter(item => Number(item.fileSizeBytes) > 0).length;
	list.innerHTML = items.length ? items.map(file => `<div class="attachment-item"><div><strong>${escapeHtml(file.originalFilename)}</strong><div class="small muted">${Math.ceil(Number(file.fileSizeBytes || 0) / 1024)} KB</div></div><button class="btn btn-secondary btn-sm" data-download="${file.id}" data-name="${escapeHtml(file.originalFilename)}" type="button">Download</button> <button class="btn btn-secondary btn-sm" data-preview="${file.id}" type="button">View</button>${own() && detail?.journal?.status === "DRAFT" ? `<button class="btn btn-danger btn-sm" data-remove-attachment="${file.id}" type="button">Remove</button>` : ""}</div>`).join("") : '<div class="muted">No supporting documents attached.</div>';
}

async function refresh() {
	if (!journalId) { detail = null; render(); await loadAttachments(); return; }
	detail = await journalApi.getJournal(journalId);
	if (detail.entryKind !== "ADJUSTING") throw new Error("This entry is not an adjusting entry.");
	await loadAttachments();
	render();
}

document.querySelector("#adjustmentHeaderForm").addEventListener("submit", async event => {
	event.preventDefault();
	if (!canCreate) return showError(new Error("Administrators cannot create adjusting entries."));
	try {
		const payload = { entryDate: document.querySelector("#entryDate").value, description: document.querySelector("#adjustmentDescription").value.trim() };
		detail = journalId ? await journalApi.updateJournal(journalId, payload) : await journalApi.createAdjustment(payload);
		journalId = detail.journal.id;
		history.replaceState(null, "", `adjusting-entry.html?id=${encodeURIComponent(journalId)}`);
		showSuccess("Adjusting-entry draft saved.");
		await refresh();
	} catch (error) { showError(error); }
});

document.querySelector("#lineForm").addEventListener("submit", async event => {
	event.preventDefault();
	const account = resolveAccount(document.querySelector("#lineAccount").value);
	const amount = document.querySelector("#lineAmount").value.trim();
	if (!account) return showError(new Error("Choose an active account from the Chart of Accounts."));
	const usedLine = (detail?.lines || []).find(line => Number(line.accountId) === Number(account.accountId) && Number(line.id) !== Number(editingLineId));
	if (usedLine) return showError(new Error(`${account.accountName} is already used in line #${usedLine.lineNumber}.`));
	if (!/^\d+(\.\d{1,2})?$/.test(amount) || Number(amount) <= 0) return showError(new Error("Enter a positive amount with no more than two decimal places."));
	const existing = editingLineId ? detail.lines.find(line => Number(line.id) === Number(editingLineId)) : null;
	const payload = { lineNumber: existing?.lineNumber || nextLineNumber(), accountId: account.accountId, side: document.querySelector("#lineSide").value, amount, description: document.querySelector("#lineDescription").value.trim() || null };
	try {
		detail = editingLineId ? await journalApi.updateLine(journalId, editingLineId, payload) : await journalApi.addLine(journalId, payload);
		editingLineId = null;
		document.querySelector("#lineForm").reset(); document.querySelector("#lineSide").value = "DEBIT"; document.querySelector("#saveLine").textContent = "Add Line";
		showSuccess("Adjusting-entry line saved."); render();
	} catch (error) { showError(error); }
});

document.querySelector("#adjustmentLines").addEventListener("click", async event => {
	const editId = event.target.dataset.editLine; const deleteId = event.target.dataset.deleteLine;
	if (editId) {
		const line = detail.lines.find(item => Number(item.id) === Number(editId)); if (!line) return;
		editingLineId = line.id; document.querySelector("#lineSide").value = line.side; document.querySelector("#lineAccount").value = accountName(line.accountId); document.querySelector("#lineAmount").value = Number(line.amount).toFixed(2); document.querySelector("#lineDescription").value = line.description || ""; document.querySelector("#saveLine").textContent = "Update Line"; render();
	}
	if (deleteId) try { detail = await journalApi.deleteLine(journalId, deleteId); editingLineId = null; showSuccess("Line removed."); render(); } catch (error) { showError(error); }
});

document.querySelector("#resetAdjustment").addEventListener("click", async () => {
	if (!journalId) return;
	if (!(await requestConfirmation({ title: "Reset adjusting-entry lines?", message: "Remove all lines from this draft? The header and attachments remain.", confirmLabel: "Reset Lines", destructive: true }))) return;
	try { detail = await journalApi.resetJournal(journalId); showSuccess("Adjusting-entry lines reset."); render(); } catch (error) { showError(error); }
});

document.querySelector("#submitAdjustment").addEventListener("click", async () => { try { detail = await journalApi.submitJournal(journalId); showSuccess("Adjusting entry submitted for Manager approval."); render(); } catch (error) { showError(error); } });
document.querySelector("#cancelAdjustment").addEventListener("click", () => location.href = "adjusting-entries.html");
document.querySelector("#uploadAttachments").addEventListener("click", async () => { const input = document.querySelector("#attachmentFiles"); if (!journalId || !input.files.length) return; try { for (const file of input.files) await journalApi.uploadAttachment(journalId, file); input.value = ""; showSuccess("Supporting documents uploaded."); await loadAttachments(); render(); } catch (error) { showError(error); } });
document.querySelector("#attachmentList").addEventListener("click", async event => { if (event.target.dataset.removeAttachment) {
 const button=event.target; button.disabled=true;
 try {
 if (await requestConfirmation({title:"Remove supporting document?",message:"Remove this file from the unsubmitted draft?",confirmLabel:"Remove",destructive:true})) {
 await journalApi.deleteAttachment(journalId,button.dataset.removeAttachment);
 await refresh(); showSuccess("Supporting document removed.");
 }
 } catch(error) {showError(error);} finally {button.disabled=false;}
 return;
 }  if (event.target.dataset.preview) { try { await previewAttachment(() => journalApi.downloadAttachment(journalId, event.target.dataset.preview)); } catch (error) { showError(String(error?.message || "").toLowerCase().includes("source document") ? new Error("Unable to access the source document. Please try again or contact your administrator.") : error); } return; } const attachmentId = event.target.dataset.download; if (!attachmentId) return; try { const result = await journalApi.downloadAttachment(journalId, attachmentId); const url = URL.createObjectURL(result.blob); const anchor = document.createElement("a"); anchor.href = url; anchor.download = event.target.dataset.name || "attachment"; anchor.click(); URL.revokeObjectURL(url); } catch (error) { showError(String(error?.message || "").toLowerCase().includes("source document") ? new Error("Unable to access the source document. Please try again or contact your administrator.") : error); } });

(async () => {
	const now = new Date(); document.querySelector("#entryDate").value = [now.getFullYear(), String(now.getMonth() + 1).padStart(2, "0"), String(now.getDate()).padStart(2, "0")].join("-");
	if (!canCreate) showError(new Error("Administrators may view adjusting entries but cannot create them."));
	try { await loadAccounts(); await refresh(); } catch (error) { showError(error); }
})();
