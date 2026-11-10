import { api } from "../api.js";
import { requestConfirmation } from "../confirm-dialog.js";
import { getSession, requireSession } from "../auth.js";
import { initializeLayout } from "../layout.js";
import { journalApi } from "../journal-api.js";
requireSession();
initializeLayout("journals");
const user = getSession(), id = new URLSearchParams(location.search).get("id"), errorBox = document.querySelector("#detailError"), successBox = document.querySelector("#detailSuccess");
let detail = null, accounts = [];
const money = v => `$${Number(v ?? 0).toLocaleString("en-US", { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;
function err(e) {
	errorBox.textContent = e?.message || "Unable to complete the request.";
	errorBox.classList.remove("hidden");
	successBox.classList.add("hidden");
}
function ok(m) {
	successBox.textContent = m;
	successBox.classList.remove("hidden");
	errorBox.classList.add("hidden");
}
function accountName(id) {
	const a = accounts.find(x => Number(x.accountId) === Number(id));
	return a ? `${a.accountNumber} — ${a.accountName}` : `Account ID ${id}`;
}
function render() {
	const j = detail.journal, own = Number(j.createdByUserId) === Number(user?.userId), lines = [...detail.lines.filter(l => l.side === "DEBIT"), ...detail.lines.filter(l => l.side === "CREDIT")];
	document.querySelector("#detailHeading").textContent = `Journal #${j.id}`;
	document.querySelector("#detailStatus").innerHTML = `<span class="journal-status ${j.status}">${j.status}</span>`;
	document.querySelector("#detailDate").textContent = j.entryDate || "—";
	document.querySelector("#detailCreator").textContent = j.createdByUserId ?? "—";
	document.querySelector("#detailReviewer").textContent = j.reviewedByUserId ?? "—";
	document.querySelector("#detailDescription").textContent = j.description || "—";
	document.querySelector("#rejectionBox").classList.toggle("hidden", !j.rejectionComment);
	document.querySelector("#rejectionReason").textContent = j.rejectionComment || "";
	document.querySelector("#detailLines").innerHTML = lines.length ? lines.map(l => `<tr class="${l.side === "CREDIT" ? "journal-credit-row" : "journal-debit-row"}"><td>${l.lineNumber}</td><td><a class="account-ledger-link" href="ledger.html?id=${l.accountId}">${accountName(l.accountId)}</a></td><td>${l.description || "—"}</td><td class="money">${l.side === "DEBIT" ? money(l.amount) : ""}</td><td class="money">${l.side === "CREDIT" ? money(l.amount) : ""}</td></tr>`).join("") : '<tr><td colspan="5"><div class="empty-state">No journal lines.</div></td></tr>';
	document.querySelector("#detailDebits").textContent = money(j.totalDebits);
	document.querySelector("#detailCredits").textContent = money(j.totalCredits);
	const editable = own && ["DRAFT", "REJECTED"].includes(j.status), link = document.querySelector("#editJournalLink");
	link.classList.toggle("hidden", !editable);
	link.href = `journal-entry.html?id=${j.id}`;
	document.querySelector("#managerReview").classList.toggle("hidden", !(user?.role === "MANAGER" && j.status === "PENDING"));
	document.querySelector("#approveJournal").disabled = own;
}
async function loadAttachments() {
	const items = await journalApi.getAttachments(id);
	document.querySelector("#detailAttachments").innerHTML = items.length ? items.map(f => `<div class="attachment-item"><div><strong>${f.originalFilename}</strong><div class="small muted">${f.mimeType}</div></div><button class="btn btn-secondary btn-sm" data-download="${f.id}" data-name="${f.originalFilename}">Download</button></div>`).join("") : '<div class="muted">No supporting documents attached.</div>';
}
async function refresh() {
	try {
		[detail, accounts] = await Promise.all([journalApi.getJournal(id), api.getAccounts({})]);
		render();
		await loadAttachments();
	}
	catch (e) {
		err(e);
	}
}
document.querySelector("#approveJournal").addEventListener("click", async () => {
	if (!(await requestConfirmation({ title: "Approve journal?", message: "Approve this journal and post it to the ledgers? This action updates account balances.", confirmLabel: "Approve and Post" })))
		return;
	try {
		detail = await journalApi.approveJournal(id);
		ok("Journal approved and posted to the affected account ledgers.");
		render();
	}
	catch (e) {
		err(e);
	}
});
const dialog = document.querySelector("#rejectDialog");
document.querySelector("#openReject").addEventListener("click", () => dialog.showModal());
document.querySelector("#cancelReject").addEventListener("click", () => dialog.close());
document.querySelector("#confirmReject").addEventListener("click", async () => {
	const c = document.querySelector("#rejectComment").value.trim();
	if (!c)
		return err(new Error("A rejection reason is required."));
	try {
		detail = await journalApi.rejectJournal(id, c);
		dialog.close();
		ok("Journal rejected.");
		render();
	}
	catch (e) {
		err(e);
	}
});
document.querySelector("#detailAttachments").addEventListener("click", async (e) => {
	const aid = e.target.dataset.download;
	if (!aid)
		return;
	try {
		const r = await journalApi.downloadAttachment(id, aid), url = URL.createObjectURL(r.blob), a = document.createElement("a");
		a.href = url;
		a.download = e.target.dataset.name || "attachment";
		a.click();
		URL.revokeObjectURL(url);
	}
	catch (x) {
		err(x);
	}
});
refresh();
