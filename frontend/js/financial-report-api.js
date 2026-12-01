import { API_BASE_URL } from "./api.js";

const SAFE_METHODS = new Set(["GET", "HEAD", "OPTIONS", "TRACE"]);
const REPORTS = new Set(["trial-balance", "post-closing-trial-balance", "income-statement", "balance-sheet", "retained-earnings"]);

async function readError(response) {
	let body = null;
	try { body = await response.json(); } catch { }
	const error = new Error(body?.error || body?.message || `Request failed with status ${response.status}.`);
	error.code = body?.code || null;
	error.status = response.status;
	return error;
}

async function getCsrf() {
	const response = await fetch(`${API_BASE_URL}/api/auth/csrf`, { credentials: "include", cache: "no-store" });
	if (!response.ok) throw await readError(response);
	const csrf = await response.json();
	if (!csrf?.headerName || !csrf?.token) throw new Error("Unable to prepare the request. Please sign in again.");
	return csrf;
}

function query(values = {}) {
	const params = new URLSearchParams();
	for (const [key, value] of Object.entries(values)) {
		if (value !== undefined && value !== null && String(value).trim() !== "") params.set(key, String(value).trim());
	}
	return params.toString();
}

async function request(path, options = {}) {
	const method = (options.method || "GET").toUpperCase();
	const headers = { ...(options.headers || {}) };
	if (options.body && !headers["Content-Type"]) headers["Content-Type"] = "application/json";
	if (!SAFE_METHODS.has(method)) {
		const csrf = await getCsrf();
		headers[csrf.headerName] = csrf.token;
	}
	const response = await fetch(`${API_BASE_URL}${path}`, { ...options, method, credentials: "include", headers });
	if (!response.ok) throw await readError(response);
	if (options.responseType === "blob") return { blob: await response.blob(), contentType: response.headers.get("content-type") || "" };
	if (response.status === 204) return null;
	const contentType = response.headers.get("content-type") || "";
	return contentType.includes("application/json") ? response.json() : response.text();
}

function reportPath(report, action, dates, format = null) {
	if (!REPORTS.has(report)) throw new Error("Unsupported financial report.");
	const values = format ? { ...dates, format } : dates;
	return `/api/reports/financial/${report}${action ? `/${action}` : ""}?${query(values)}`;
}

export const financialReportApi = {
	getTrialBalance(asOf) { return request(`/api/reports/financial/trial-balance?${query({ asOf })}`); },
	getPostClosingTrialBalance(asOf) { return request(`/api/reports/financial/post-closing-trial-balance?${query({ asOf })}`); },
	getIncomeStatement(from, to) { return request(`/api/reports/financial/income-statement?${query({ from, to })}`); },
	getBalanceSheet(asOf) { return request(`/api/reports/financial/balance-sheet?${query({ asOf })}`); },
	getRetainedEarnings(from, to) { return request(`/api/reports/financial/retained-earnings?${query({ from, to })}`); },
	getSummary(from, to) { return request(`/api/reports/financial/summary?${query({ from, to })}`); },
	downloadReport(report, dates, format = "pdf") {
		if (!["pdf", "html"].includes(format)) throw new Error("Download format must be PDF or HTML.");
		return request(reportPath(report, "download", dates, format), { responseType: "blob" });
	},
	emailReport(report, dates, recipientEmail = null) {
		return request(reportPath(report, "email", dates), {
			method: "POST",
			body: JSON.stringify(recipientEmail == null ? {} : { recipientEmail })
		});
	}
};
