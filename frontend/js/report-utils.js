import { API_BASE_URL } from "../api.js";

export const escapeHtml = value => String(value ?? "").replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]);
export const money = value => "$" + Number(value ?? 0).toLocaleString("en-US", { minimumFractionDigits: 2, maximumFractionDigits: 2 });
export const dateTime = value => value ? new Date(value).toLocaleString("en-US") : "—";
export async function reportRequest(path, params = {}) {
	const query = new URLSearchParams();
	for (const [key, val] of Object.entries(params)) if (val !== null && val !== undefined && String(val) !== "") query.set(key, String(val));
	const response = await fetch(API_BASE_URL + path + (query.size ? "?" + query : ""), { credentials: "include" });
	if (!response.ok) {
		let message = "Unable to load report (" + response.status + ").";
		try { const body = await response.json(); message = body.message || body.error || message; } catch {}
		throw new Error(message);
	}
	return response.json();
}
export function exportRows(rows, name, format) {
	const payload = format === "json" ? JSON.stringify(rows, null, 2) :
		rows.length ? [Object.keys(rows[0]).map(csvValue).join(","), ...rows.map(row => Object.values(row).map(csvValue).join(","))].join("\r\n") : "";
	const blob = new Blob([payload], { type: format === "json" ? "application/json" : "text/csv;charset=utf-8" });
	const url = URL.createObjectURL(blob);
	const a = document.createElement("a");
	a.href = url; a.download = name + "-" + new Date().toISOString().slice(0,10) + "." + format;
	document.body.append(a); a.click(); a.remove();
	setTimeout(() => URL.revokeObjectURL(url), 1000);
}
function csvValue(value) {
	const s = String(value ?? "");
	return /^[=+\-@\t\r]/.test(s) || /[",\n\r]/.test(s)
		? '"' + ( /^[=+\-@\t\r]/.test(s) ? "'" : "" ) + s.replaceAll('"', '""') + '"' : s;
}
