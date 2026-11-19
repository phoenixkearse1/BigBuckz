import { previewAttachment } from "../attachment-preview.js";
import { journalReference } from "../journal-reference.js";
import { api } from "../api.js";
import { requestConfirmation } from "../confirm-dialog.js";
import { getSession, requireSession } from "../auth.js";
import { initializeLayout } from "../layout.js";
import { journalApi } from "../journal-api.js";
import { escapeHtml } from "../financial-report-utils.js";

requireSession();
initializeLayout("journals");
const user = getSession();
const id = new URLSearchParams(location.search).get("id");
const errorBox = document.querySelector("#detailError");
const successBox = document.querySelector("#detailSuccess");
let detail = null;
let accounts = [];
const money = value => `$${Number(value ?? 0).toLocaleString("en-US", { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;
function err(error) { errorBox.textContent = error?.message || "Unable to complete the request."; errorBox.classList.remove("hidden"); successBox.classList.add("hidden"); }
function ok(message) { successBox.textContent = message; successBox.classList.remove("hidden"); errorBox.classList.add("hidden"); }
function accountName(accountId) { const account = accounts.find(item => Number(item.accountId) === Number(accountId)); return account ? `${account.accountNumber} — ${account.accountName}` : `Account ID ${accountId}`; }

function postingReference(line, approved) {
    if (!approved) return "—";
    return `<a class="journal-posting-reference" href="journal-detail.html?id=${encodeURIComponent(line.journalEntryId)}" title="View source journal">${escapeHtml(journalReference(line.journalEntryId))}</a>`;
}

function render() {
	const journal = detail.journal;
	const adjusting = detail.entryKind === "ADJUSTING";
	const own = Number(journal.createdByUserId) === Number(user?.userId);
	const lines = [...detail.lines.filter(line => line.side === "DEBIT"), ...detail.lines.filter(line => line.side === "CREDIT")];
	document.querySelector("#detailHeading").textContent = adjusting ? `Adjusting Entry #${journal.id}` : `Journal #${journal.id}`;
	document.querySelector("#detailStatus").innerHTML = `<span class="journal-status ${escapeHtml(journal.status)}">${escapeHtml(journal.status)}</span>`;
	document.querySelector("#detailDate").textContent = journal.entryDate || "—";
	document.querySelector("#detailCreator").textContent = journal.createdByUserId ?? "—";
	document.querySelector("#detailReviewer").textContent = journal.reviewedByUserId ?? "—";
	document.querySelector("#detailDescription").textContent = journal.description || "—";
	document.querySelector("#rejectionBox").classList.toggle("hidden", !journal.rejectionComment);
	document.querySelector("#rejectionReason").textContent = journal.rejectionComment || "";
	document.querySelector("#detailLines").innerHTML = lines.length ? lines.map(line => `<tr class="${line.side === "CREDIT" ? "journal-credit-row" : "journal-debit-row"}"><td>${escapeHtml(line.lineNumber)}</td><td><a class="account-ledger-link" href="ledger.html?id=${encodeURIComponent(line.accountId)}">${escapeHtml(accountName(line.accountId))}</a></td><td>${escapeHtml(line.description || "—")}</td><td class="journal-pr-cell">${postingReference(line, journal.status === "APPROVED")}</td><td class="money">${line.side === "DEBIT" ? money(line.amount) : ""}</td><td class="money">${line.side === "CREDIT" ? money(line.amount) : ""}</td></tr>`).join("") : '<tr><td colspan="6"><div class="empty-state">No journal lines.</div></td></tr>';
	document.querySelector("#detailDebits").textContent = money(journal.totalDebits);
	document.querySelector("#detailCredits").textContent = money(journal.totalCredits);
	const editable = own && ["DRAFT", "REJECTED"].includes(journal.status);
	const editLink = document.querySelector("#editJournalLink");
	editLink.classList.toggle("hidden", !editable);
	editLink.href = adjusting ? `adjusting-entry.html?id=${encodeURIComponent(journal.id)}` : `journal-entry.html?id=${encodeURIComponent(journal.id)}`;
	const backLink = document.querySelector(".page-heading .actions a.btn-secondary");
	if (backLink) { backLink.href = adjusting ? "adjusting-entries.html" : "journals.html"; backLink.textContent = adjusting ? "Back to Adjusting Entries" : "Back to Journal Status"; }
	document.querySelector("#managerReview").classList.toggle("hidden", !(user?.role === "MANAGER" && journal.status === "PENDING"));
	document.querySelector("#approveJournal").disabled = own;
}

async function loadAttachments() { const items = await journalApi.getAttachments(id); document.querySelector("#detailAttachments").innerHTML = items.length ? items.map(file => `<div class="attachment-item"><div><strong>${escapeHtml(file.originalFilename)}</strong><div class="small muted">${escapeHtml(file.mimeType)}</div></div><button class="btn btn-secondary btn-sm" data-download="${file.id}" data-name="${escapeHtml(file.originalFilename)}" type="button">Download</button> <button class="btn btn-secondary btn-sm" data-preview="${file.id}" type="button">View</button></div>`).join("") : '<div class="muted">No supporting documents attached.</div>'; }
async function refresh() { try { [detail, accounts] = await Promise.all([journalApi.getJournal(id), api.getAccounts({})]); render(); await loadAttachments(); } catch (error) { err(error); } }

document.querySelector("#approveJournal").addEventListener("click", async () => {
	const adjusting = detail?.entryKind === "ADJUSTING";
	if (!(await requestConfirmation({ title: adjusting ? "Approve adjusting entry?" : "Approve journal?", message: adjusting ? "Approve this adjusting entry and post it to the ledgers and financial reports?" : "Approve this journal and post it to the ledgers?", confirmLabel: "Approve and Post" }))) return;
	try { detail = await journalApi.approveJournal(id); ok(adjusting ? "Adjusting entry approved. Refresh the affected ledger and financial reports." : "Journal approved and posted to the affected account ledgers."); render(); } catch (error) { err(error); }
});
const dialog = document.querySelector("#rejectDialog");
document.querySelector("#openReject").addEventListener("click", () => dialog.showModal());
document.querySelector("#cancelReject").addEventListener("click", () => dialog.close());
document.querySelector("#confirmReject").addEventListener("click", async () => { const comment = document.querySelector("#rejectComment").value.trim(); if (!comment) return err(new Error("A rejection reason is required.")); try { detail = await journalApi.rejectJournal(id, comment); dialog.close(); ok(detail.entryKind === "ADJUSTING" ? "Adjusting entry rejected." : "Journal rejected."); render(); } catch (error) { err(error); } });
document.querySelector("#detailAttachments").addEventListener("click", async event => { if (event.target.dataset.preview) { try { await previewAttachment(() => journalApi.downloadAttachment(id, event.target.dataset.preview)); } catch(error) { err(error); } return; } const attachmentId = event.target.dataset.download; if (!attachmentId) return; try { const result = await journalApi.downloadAttachment(id, attachmentId); const url = URL.createObjectURL(result.blob); const anchor = document.createElement("a"); anchor.href = url; anchor.download = event.target.dataset.name || "attachment"; anchor.click(); URL.revokeObjectURL(url); } catch (error) { err(error); } });
refresh();
