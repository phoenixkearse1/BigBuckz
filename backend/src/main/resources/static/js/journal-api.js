import { API_BASE_URL } from "./api.js";

const SAFE_METHODS = new Set(["GET", "HEAD", "OPTIONS", "TRACE"]);

async function readError(response) {
	let body = null;
	try { body = await response.json(); } catch { }
	const error = new Error(body?.error || body?.message || `Request failed with status ${response.status}.`);
	error.code = body?.code || null;
	error.status = response.status;
	error.body = body;
	return error;
}

async function getCsrf() {
	const response = await fetch(`${API_BASE_URL}/api/auth/csrf`, { credentials: "include", cache: "no-store" });
	if (!response.ok) throw await readError(response);
	const csrf = await response.json();
	if (!csrf?.headerName || !csrf?.token) throw new Error("Unable to prepare the request. Please sign in again.");
	return csrf;
}

async function journalRequest(path, options = {}) {
	const method = (options.method || "GET").toUpperCase();
	const headers = { ...(options.headers || {}) };
	if (options.body && !(options.body instanceof FormData) && !headers["Content-Type"]) headers["Content-Type"] = "application/json";
	if (!SAFE_METHODS.has(method)) {
		const csrf = await getCsrf();
		headers[csrf.headerName] = csrf.token;
	}
	const response = await fetch(`${API_BASE_URL}${path}`, { ...options, method, credentials: "include", headers });
	if (!response.ok) throw await readError(response);
	if (options.responseType === "blob") return { blob: await response.blob(), contentType: response.headers.get("content-type") || "", disposition: response.headers.get("content-disposition") || "" };
	if (response.status === 204) return null;
	const contentType = response.headers.get("content-type") || "";
	return contentType.includes("application/json") ? response.json() : response.text();
}

function buildQuery(filters, allowed) {
	const params = new URLSearchParams();
	for (const key of allowed) {
		const value = filters?.[key];
		if (value !== undefined && value !== null && String(value).trim() !== "") params.set(key, String(value).trim());
	}
	return params.toString();
}

export const journalApi = {
	getJournals(filters = {}) {
		const q = buildQuery(filters, ["status", "from", "to", "accountName", "amount", "limit", "offset"]);
		return journalRequest(`/api/journals${q ? `?${q}` : ""}`);
	},
	getAdjustments(filters = {}) {
		const q = buildQuery(filters, ["status", "from", "to", "accountName", "amount", "limit", "offset"]);
		return journalRequest(`/api/journals/adjustments${q ? `?${q}` : ""}`);
	},
	getAccountSummaries(ids) { const q = new URLSearchParams(); ids.forEach(id => q.append("ids", String(id))); return journalRequest(`/api/journals/account-summaries?${q}`); },
	getJournal(id) { return journalRequest(`/api/journals/${id}`); },
	createJournal(data) { return journalRequest("/api/journals", { method: "POST", body: JSON.stringify(data) }); },
	createClosing(data) { return journalRequest("/api/journals/closing", { method: "POST", body: JSON.stringify(data) }); },
	getClosingAdvice(id) { return journalRequest(`/api/journals/${id}/closing-advice`); },
	createAdjustment(data) { return journalRequest("/api/journals/adjustments", { method: "POST", body: JSON.stringify(data) }); },
	updateJournal(id, data) { return journalRequest(`/api/journals/${id}`, { method: "PUT", body: JSON.stringify(data) }); },
	addLine(journalId, data) { return journalRequest(`/api/journals/${journalId}/lines`, { method: "POST", body: JSON.stringify(data) }); },
	updateLine(journalId, lineId, data) { return journalRequest(`/api/journals/${journalId}/lines/${lineId}`, { method: "PUT", body: JSON.stringify(data) }); },
	deleteLine(journalId, lineId) { return journalRequest(`/api/journals/${journalId}/lines/${lineId}`, { method: "DELETE" }); },
	deleteDraft(id) { return journalRequest(`/api/journals/${id}`, { method: "DELETE" }); },
	resetJournal(id) { return journalRequest(`/api/journals/${id}/reset`, { method: "PUT" }); },
	submitJournal(id) { return journalRequest(`/api/journals/${id}/submit`, { method: "PUT" }); },
	approveJournal(id) { return journalRequest(`/api/journals/${id}/approve`, { method: "PUT" }); },
	rejectJournal(id, rejectionComment) { return journalRequest(`/api/journals/${id}/reject`, { method: "PUT", body: JSON.stringify({ rejectionComment }) }); },
	getLedger(accountId, filters = {}) {
		const q = buildQuery(filters, ["from", "to", "accountName", "amount", "limit", "offset"]);
		return journalRequest(`/api/accounts/${accountId}/ledger${q ? `?${q}` : ""}`);
	},
	deleteAttachment(journalId, attachmentId) { return journalRequest(`/api/journals/${journalId}/attachments/${attachmentId}`, { method: "DELETE" }); },
	getAttachments(journalId) { return journalRequest(`/api/journals/${journalId}/attachments`); },
	uploadAttachment(journalId, file) { const form = new FormData(); form.append("file", file); return journalRequest(`/api/journals/${journalId}/attachments`, { method: "POST", body: form }); },
	downloadAttachment(journalId, attachmentId) { return journalRequest(`/api/journals/${journalId}/attachments/${attachmentId}/download`, { responseType: "blob" }); },
	getEmailRecipients(accountId) { return journalRequest(`/api/accounts/${accountId}/email-recipients`); },
	sendAccountEmail(accountId, data) { return journalRequest(`/api/accounts/${accountId}/email`, { method: "POST", body: JSON.stringify(data) }); }
};
