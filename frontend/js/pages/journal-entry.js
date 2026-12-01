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
const params = new URLSearchParams(location.search);
let journalId = params.get("id"), detail = null, accounts = [], editingLineId = null;
const canCreate = ["MANAGER", "ACCOUNTANT"].includes(user?.role);
let sourceDocumentCount = 0;
let closingAdvice = null;
const errorBox = document.querySelector("#journalError"), successBox = document.querySelector("#journalSuccess");
const money = v => `$${Number(v ?? 0).toLocaleString("en-US", { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;
function showError(e) { errorBox.textContent = e?.message || "Unable to complete the request."; errorBox.classList.remove("hidden"); successBox.classList.add("hidden"); }
function showSuccess(m) { successBox.textContent = m; successBox.classList.remove("hidden"); errorBox.classList.add("hidden"); }
function own() { return detail?.journal && Number(detail.journal.createdByUserId) === Number(user?.userId); }
function editable() { return ["DRAFT", "REJECTED"].includes(detail?.journal?.status); }
function accountDisplay(a) { return `${a.accountNumber} — ${a.accountName}`; }
function resolveAccount(v) { const n = v.trim().toLowerCase().replace(/ \(used in line #[0-9]+\)$/i, ""); return accounts.find(a => accountDisplay(a).toLowerCase() === n || a.accountName.toLowerCase() === n || String(a.accountNumber) === n); }
function usedAccountLines() {
	return new Map((detail?.lines || [])
		.filter(line => Number(line.id) !== Number(editingLineId))
		.map(line => [Number(line.accountId), Number(line.lineNumber)]));
}
const accountInput = document.querySelector("#lineAccount");
const accountOptions = document.querySelector("#accountOptions");
let activeOption = -1;
function closeAccountOptions() {
    accountOptions.hidden = true;
    accountInput.setAttribute("aria-expanded", "false");
    accountInput.removeAttribute("aria-activedescendant");
    activeOption = -1;
}
function refreshAccountOptions(showAll = false) {
    const used = usedAccountLines();
    const query = showAll ? "" : accountInput.value.trim().toLowerCase();
    accountOptions.replaceChildren();
    activeOption = -1;
    accountInput.removeAttribute("aria-activedescendant");
    for (const account of accounts.filter(a => accountDisplay(a).toLowerCase().includes(query))) {
        const option = document.createElement("div");
        option.id = `account-option-${account.accountId}`;
        option.setAttribute("role", "option");
        option.setAttribute("aria-selected", "false");
        option.setAttribute("aria-disabled", String(used.has(Number(account.accountId))));
        option.className = "account-option";
        option.textContent = accountDisplay(account);
        option.dataset.value = accountDisplay(account);
        accountOptions.append(option);
    }
    if (!accountOptions.children.length) {
        const empty = document.createElement("div");
        empty.className = "account-option";
        empty.textContent = "No matching accounts";
        accountOptions.append(empty);
    }
}
function openAccountOptions(showAll = false) {
    if (accountInput.matches(":disabled")) return;
    refreshAccountOptions(showAll);
    accountOptions.hidden = false;
    accountInput.setAttribute("aria-expanded", "true");
}
function chooseAccount(option) {
    if (!option?.dataset.value || option.getAttribute("aria-disabled") === "true") return;
    accountInput.value = option.dataset.value;
    closeAccountOptions();
    accountInput.dispatchEvent(new Event("change", { bubbles: true }));
}
accountInput.addEventListener("click", () => openAccountOptions(Boolean(resolveAccount(accountInput.value))));
accountInput.addEventListener("input", () => openAccountOptions());
accountInput.addEventListener("blur", closeAccountOptions);
accountOptions.addEventListener("pointerdown", event => event.preventDefault());
accountOptions.addEventListener("click", event => chooseAccount(event.target.closest("[role=option]")));
accountInput.addEventListener("keydown", event => {
    if (event.key === "Escape") { closeAccountOptions(); return; }
    if (["ArrowDown", "ArrowUp"].includes(event.key)) {
        event.preventDefault();
        if (accountOptions.hidden) openAccountOptions(Boolean(resolveAccount(accountInput.value)));
        const options = [...accountOptions.querySelectorAll('[role=option][aria-disabled=false]')];
        if (!options.length) return;
        activeOption = activeOption < 0 ? (event.key === "ArrowDown" ? 0 : options.length - 1) : (activeOption + (event.key === "ArrowDown" ? 1 : -1) + options.length) % options.length;
        options.forEach((option, index) => option.setAttribute("aria-selected", String(index === activeOption)));
        accountInput.setAttribute("aria-activedescendant", options[activeOption].id);
        options[activeOption].scrollIntoView({ block: "nearest" });
    } else if (event.key === "Enter" && !accountOptions.hidden) {
        event.preventDefault();
        chooseAccount(accountOptions.querySelector('[aria-selected=true]'));
    }
});
accountInput.form.addEventListener("reset", closeAccountOptions);

function accountName(id) { const a = accounts.find(x => Number(x.accountId) === Number(id)); return a ? accountDisplay(a) : `Account ID ${id}`; }
function nextLineNumber() { return Math.max(0, ...(detail?.lines || []).map(l => Number(l.lineNumber) || 0)) + 1; }
function showClosingAdvice() {
	const hint = document.querySelector("#closingAdvice");
	const account = resolveAccount(document.querySelector("#lineAccount").value);
	if (!detail?.closing || !account || !closingAdvice) { hint.classList.add("hidden"); return; }
	const suggestion = closingAdvice.accounts.find(item => Number(item.accountId) === Number(account.accountId));
	if (suggestion) hint.textContent = `Posted balance as of the saved entry date: enter ${suggestion.side.toLowerCase()} ${money(suggestion.amount)} to close this account.`;
	else if (account.category === "Equity" && account.statement === "RE" && account.normalSide === "CREDIT" && closingAdvice.balancingSide) hint.textContent = `The saved lines need ${closingAdvice.balancingSide.toLowerCase()} ${money(closingAdvice.balancingAmount)} to balance.`;
	else hint.textContent = "No closing amount is suggested for this account.";
	hint.classList.remove("hidden");
}
async function refreshClosingAdvice() {
	closingAdvice = null;
	if (detail?.closing && own() && editable()) closingAdvice = await journalApi.getClosingAdvice(journalId);
	showClosingAdvice();
}
document.querySelector("#lineAccount").addEventListener("change", showClosingAdvice);
accountInput.addEventListener("input", showClosingAdvice);
async function loadAccounts() { accounts = await api.getAccounts({ active: "true" }); refreshAccountOptions(); }
function render() {
	const j = detail?.journal, lines = detail?.lines || [], debits = lines.filter(l => l.side === "DEBIT"), credits = lines.filter(l => l.side === "CREDIT"), ordered = [...debits, ...credits];
	document.querySelector("#journalHeading").textContent = j ? `${detail.closing ? "Closing" : "Journal"} Entry #${j.id}` : "Create Journal Entry";
	document.querySelector("#entryPurpose").value = detail?.closing ? "closing" : "standard";
	document.querySelector("#entryPurpose").disabled = Boolean(j);
	document.querySelector("#draftStatus").textContent = j ? `Status: ${j.status}` : "Draft has not been created.";
	if (j) {
		document.querySelector("#entryDate").value = j.entryDate || "";
		document.querySelector("#journalDescription").value = j.description || "";
	}
	const canEdit = Boolean(j && own() && editable());
	document.querySelector("#lineSection").disabled = !canEdit;
	document.querySelector("#attachmentFiles").disabled = !canEdit;
	document.querySelector("#uploadAttachments").disabled = !canEdit;
	document.querySelector("#resetJournal").disabled = !(canEdit && j.status === "DRAFT");
	document.querySelector("#journalLines").innerHTML = ordered.length ? ordered.map(l => `<tr class="${l.side === "CREDIT" ? "journal-credit-row" : "journal-debit-row"}${Number(editingLineId) === Number(l.id) && editingLineId !== null ? " journal-line-selected" : ""}" data-line-id="${l.id}"><td>${l.lineNumber}</td><td><a class="account-ledger-link" href="ledger.html?id=${l.accountId}">${escapeHtml(accountName(l.accountId))}</a></td><td>${escapeHtml(l.description || "—")}</td><td class="money">${l.side === "DEBIT" ? money(l.amount) : ""}</td><td class="money">${l.side === "CREDIT" ? money(l.amount) : ""}</td><td>${canEdit ? `<button class="btn btn-secondary btn-sm" data-edit-line="${l.id}" type="button">Edit</button> <button class="btn btn-danger btn-sm" data-delete-line="${l.id}" type="button">Remove</button>` : "—"}</td></tr>`).join("") : '<tr><td colspan="6"><div class="empty-state">No journal lines yet.</div></td></tr>';
	document.querySelector("#debitTotal").textContent = money(j?.totalDebits);
	document.querySelector("#creditTotal").textContent = money(j?.totalCredits);
	const valid = Boolean(j?.balanced) && debits.length > 0 && credits.length > 0;
	document.querySelector("#balanceState").textContent = valid ? "Balanced" : "Not balanced";
	document.querySelector("#submitJournal").disabled = !(canEdit && valid && sourceDocumentCount > 0);
	const requiredNote = document.querySelector("#sourceDocumentRequired");
	if (requiredNote) requiredNote.textContent = canEdit && sourceDocumentCount === 0 ? "Required: upload at least one source document before submission." : "";
	refreshAccountOptions();
}
async function loadAttachments() {
	sourceDocumentCount = 0;
	document.querySelector("#submitJournal").disabled = true;
	const list = document.querySelector("#attachmentList");
	if (!journalId) {
		list.innerHTML = '<div class="muted">Save the draft before uploading supporting documents.</div>';
		return;
	}
	const items = await journalApi.getAttachments(journalId);
	sourceDocumentCount = items.filter(item => Number(item.fileSizeBytes) > 0).length;
	list.innerHTML = items.length ? items.map(f => `<div class="attachment-item"><div><strong>${escapeHtml(f.originalFilename)}</strong><div class="small muted">${Math.ceil(Number(f.fileSizeBytes || 0) / 1024)} KB</div></div><button class="btn btn-secondary btn-sm" data-download="${f.id}" data-name="${escapeHtml(f.originalFilename)}" type="button">Download</button> <button class="btn btn-secondary btn-sm" data-preview="${f.id}" type="button">View</button></div>`).join("") : '<div class="muted">No supporting documents attached.</div>';
}
async function refresh() {
	if (!journalId) {
		detail = null;
		render();
		return;
	}
	detail = await journalApi.getJournal(journalId);
	await loadAttachments();
	render();
	await refreshClosingAdvice();
}
document.querySelector("#journalHeaderForm").addEventListener("submit", async (e) => {
	e.preventDefault();
	if (!canCreate)
		return showError(new Error("Administrators cannot create journal entries."));
	try {
		const payload = { entryDate: document.querySelector("#entryDate").value, description: document.querySelector("#journalDescription").value.trim() };
		detail = journalId ? await journalApi.updateJournal(journalId, payload) : document.querySelector("#entryPurpose").value === "closing" ? await journalApi.createClosing(payload) : await journalApi.createJournal(payload);
		journalId = detail.journal.id;
		history.replaceState(null, "", `journal-entry.html?id=${journalId}`);
		showSuccess("Draft saved.");
		await refresh();
	}
	catch (err) {
		showError(err);
	}
});
document.querySelector("#lineForm").addEventListener("submit", async (e) => {
	e.preventDefault();
	const a = resolveAccount(document.querySelector("#lineAccount").value), amount = document.querySelector("#lineAmount").value.trim();
	if (!a)
		return showError(new Error("Choose an active account from the Chart of Accounts."));
	if ((detail?.lines || []).some(l => Number(l.accountId) === Number(a.accountId) && Number(l.id) !== Number(editingLineId)))
		{
			const usedLine = (detail?.lines || []).find(line => Number(line.accountId) === Number(a.accountId) && Number(line.id) !== Number(editingLineId));
			return showError(new Error(`${a.accountName} is already used in line #${usedLine?.lineNumber ?? "?"}.`));
		}
	if (!/^\d+(\.\d{1,2})?$/.test(amount) || Number(amount) <= 0)
		return showError(new Error("Enter a positive amount with no more than two decimal places."));
	const existing = editingLineId ? detail.lines.find(l => Number(l.id) === Number(editingLineId)) : null, payload = { lineNumber: existing?.lineNumber || nextLineNumber(), accountId: a.accountId, side: document.querySelector("#lineSide").value, amount, description: document.querySelector("#lineDescription").value.trim() || null };
	try {
		detail = editingLineId ? await journalApi.updateLine(journalId, editingLineId, payload) : await journalApi.addLine(journalId, payload);
		editingLineId = null;
		document.querySelector("#lineForm").reset();
		document.querySelector("#lineSide").value = "DEBIT";
		document.querySelector("#saveLine").textContent = "Add Line";
		render();
		await refreshClosingAdvice();
	}
	catch (err) {
		showError(err);
	}
});
document.querySelector("#journalLines").addEventListener("click", async (e) => {
	const editId = e.target.dataset.editLine, deleteId = e.target.dataset.deleteLine;
	if (editId) {
		const l = detail.lines.find(x => Number(x.id) === Number(editId));
		if (!l)
			return;
		editingLineId = l.id;
		refreshAccountOptions();
		document.querySelector("#lineSide").value = l.side;
		document.querySelector("#lineAccount").value = accountName(l.accountId);
		document.querySelector("#lineAmount").value = Number(l.amount).toFixed(2);
		document.querySelector("#lineDescription").value = l.description || "";
		document.querySelector("#saveLine").textContent = "Update Line";
		render();
		showClosingAdvice();
		document.querySelector("#journalLines .journal-line-selected")?.scrollIntoView({ block: "nearest" });
	}
	if (deleteId) {
		try {
			detail = await journalApi.deleteLine(journalId, deleteId);
			if (Number(editingLineId) === Number(deleteId)) editingLineId = null;
			render();
			await refreshClosingAdvice();
		}
		catch (err) {
			showError(err);
		}
	}
});
document.querySelector("#resetJournal").addEventListener("click", async () => {
	if (!journalId || !(await requestConfirmation({ title: "Reset draft lines?", message: "Remove all lines from this draft? Saved attachments and the journal header will remain.", confirmLabel: "Reset Lines", destructive: true })))
		return;
	try {
		detail = await journalApi.resetJournal(journalId);
		render();
		await refreshClosingAdvice();
	}
	catch (e) {
		showError(e);
	}
});
document.querySelector("#submitJournal").addEventListener("click", async () => {
	try {
		detail = await journalApi.submitJournal(journalId);
		showSuccess("Journal submitted for manager approval.");
		render();
		await refreshClosingAdvice();
	}
	catch (e) {
		showError(e);
	}
});
document.querySelector("#clearJournalHeader").addEventListener("click", () => {
  // Clear the unsaved header inputs only. Existing saved journal data is unchanged.
  document.querySelector("#entryDate").value = "";
  document.querySelector("#journalDescription").value = "";
});
document.querySelector("#clearLineInputs").addEventListener("click", () => {
  // A Clear All click never removes previously saved journal lines.
  document.querySelector("#lineForm").reset();
  document.querySelector("#lineSide").value = "DEBIT";
  editingLineId = null;
  document.querySelector("#saveLine").textContent = "Add Line";
  render();
  showClosingAdvice();
});
document.querySelector("#cancelJournal").addEventListener("click", () => location.href = "journals.html");
document.querySelector("#uploadAttachments").addEventListener("click", async () => {
	const input = document.querySelector("#attachmentFiles");
	if (!journalId || !input.files.length)
		return;
	try {
		for (const file of input.files)
			await journalApi.uploadAttachment(journalId, file);
		input.value = "";
		showSuccess("Supporting documents uploaded.");
		await loadAttachments();
		render();
	}
	catch (e) {
		if (String(e?.message || "").includes("source document"))
			showError(new Error("Unable to access the source document. Please try again or contact your administrator."));
		else showError(e);
	}
});
document.querySelector("#attachmentList").addEventListener("click", async (e) => { if (e.target.dataset.preview) { try { await previewAttachment(() => journalApi.downloadAttachment(journalId, e.target.dataset.preview)); } catch (error) { showError(String(error?.message || "").includes("source document") ? new Error("Unable to access the source document. Please try again or contact your administrator.") : error); } return; }
	const id = e.target.dataset.download;
	if (!id)
		return;
	try {
		const r = await journalApi.downloadAttachment(journalId, id), url = URL.createObjectURL(r.blob), a = document.createElement("a");
		a.href = url;
		a.download = e.target.dataset.name || "attachment";
		a.click();
		URL.revokeObjectURL(url);
	}
	catch (err) {
		showError(err);
	}
});
const dialog = document.querySelector("#calculatorDialog"), display = document.querySelector("#calcDisplay");
let current = "0", stored = null, operation = null;
function parseCents(t) {
	const m = String(t).match(/^(-?)(\d+)(?:\.(\d*))?$/);
	if (!m)
		throw new Error("Invalid number");
	const sign = m[1] === "-" ? -1n : 1n, whole = BigInt(m[2]), d = (m[3] || "").padEnd(3, "0");
	let cents = whole * 100n + BigInt(d.slice(0, 2) || "0");
	if (Number(d[2] || "0") >= 5)
		cents += 1n;
	return sign * cents;
}
function formatCents(c) { const neg = c < 0n, v = neg ? -c : c; return `${neg ? "-" : ""}${v / 100n}.${String(v % 100n).padStart(2, "0")}`; }
function roundedDivide(a, b) {
	if (b === 0n)
		throw new Error("Cannot divide by zero");
	const neg = (a < 0n) !== (b < 0n);
	let x = a < 0n ? -a : a, y = b < 0n ? -b : b, q = x / y;
	if ((x % y) * 2n >= y)
		q += 1n;
	return neg ? -q : q;
}
function calc(a, b, op) {
	if (op === "+")
		return a + b;
	if (op === "-")
		return a - b;
	if (op === "*")
		return roundedDivide(a * b, 100n);
	if (op === "/")
		return roundedDivide(a * 100n, b);
	return b;
}
function updateDisplay() { display.value = current.includes(".") ? current : formatCents(parseCents(current)); }
document.querySelector("#openCalculator").addEventListener("click", () => dialog.showModal());
document.querySelector("#closeCalculator").addEventListener("click", () => dialog.close());
document.querySelector("#calcKeys").addEventListener("click", e => {
	const key = e.target.dataset.calc;
	if (!key)
		return;
	try {
		if (/^\d$/.test(key))
			current = current === "0" ? key : current + key;
		else if (key === "." && !current.includes("."))
			current += ".";
		else if (key === "C") {
			current = "0";
			stored = null;
			operation = null;
		}
		else if (["+", "-", "*", "/"].includes(key)) {
			stored = parseCents(current);
			operation = key;
			current = "0";
		}
		else if (key === "=" && stored !== null && operation) {
			current = formatCents(calc(stored, parseCents(current), operation));
			stored = null;
			operation = null;
		}
		updateDisplay();
	}
	catch (err) {
		display.value = err.message;
		current = "0";
		stored = null;
		operation = null;
	}
});
(async () => {
	document.querySelector("#entryDate").value = new Date().toISOString().slice(0, 10);
	if (!canCreate)
		showError(new Error("Administrators may view journals and ledgers but cannot create journal entries."));
	try {
		await loadAccounts();
		await refresh();
	}
	catch (e) {
		showError(e);
	}
})();
