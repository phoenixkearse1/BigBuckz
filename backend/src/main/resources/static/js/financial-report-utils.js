/** Escape untrusted server data before inserting it into an HTML template or attribute. */
export function escapeHtml(value) {
    return String(value ?? "").replace(/[&<>"']/g, char => ({
        "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
    })[char]);
}

/** Sprint 4: every real account reference in a report links to its ledger.
 * A report-only summary row (no accountId) is plain text, never a dead link.
 * Always escape display values before constructing HTML.
 */
export function accountLedgerLink(accountId, displayValue) {
    const label = escapeHtml(displayValue ?? "—");
    const id = String(accountId ?? "");
    if (!/^[1-9][0-9]*$/.test(id)) return label;
    return `<a class="account-ledger-link" href="ledger.html?id=${encodeURIComponent(id)}">${label}</a>`;
}

export function money(value) {
	return Number(value ?? 0).toLocaleString("en-US", { style: "currency", currency: "USD", minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

export function todayLocal() {
	const now = new Date();
	return [now.getFullYear(), String(now.getMonth() + 1).padStart(2, "0"), String(now.getDate()).padStart(2, "0")].join("-");
}

export function validateRange(from, to) {
	if (!from || !to) throw new Error("Choose both a start date and an end date.");
	if (from > to) throw new Error("The start date cannot be after the end date.");
}

export function showError(box, error) {
	box.textContent = error?.message || String(error || "Unable to complete the request.");
	box.classList.remove("hidden");
}

export function clearError(box) {
	box.textContent = "";
	box.classList.add("hidden");
}

export function saveBlob(blob, filename) {
	const url = URL.createObjectURL(blob);
	const anchor = document.createElement("a");
	anchor.href = url;
	anchor.download = filename;
	document.body.append(anchor);
	anchor.click();
	anchor.remove();
	setTimeout(() => URL.revokeObjectURL(url), 0);
}

export function filename(report, dates, format) {
	const datePart = dates.asOf ? dates.asOf : `${dates.from}_to_${dates.to}`;
	return `${report}_${datePart}.${format}`;
}

/** Display-only filtering. Never alter the summary totals returned by the database. */
export function nonZeroReportRows(rows, fields) {
    return rows.filter(row => fields.some(field => {
        const value = Number(row[field] ?? 0);
        return Number.isFinite(value) && Math.abs(value) >= 0.005;
    }));
}

/** Accessible proportional bars for an at-a-glance comparison; values come
 * from the existing SQL report and never substitute for the numeric table. */
export function summaryBarChart(items) {
    const max = Math.max(0, ...items.map(item => Math.abs(Number(item.amount) || 0)));
    return items.map(item => {
        const amount = Number(item.amount) || 0;
        const percentage = max > 0 ? Math.abs(amount) / max * 100 : 0;
        const tone = ["positive", "negative", "total"].includes(item.tone) ? item.tone : "total";
        return `<div class="financial-bar-row"><span class="financial-bar-label">${escapeHtml(item.label)}</span>
          <div class="financial-bar-track" role="img" aria-label="${escapeHtml(item.label)}: ${escapeHtml(money(amount))}">
            <span class="financial-bar-fill ${tone}" style="width:${percentage.toFixed(2)}%"></span>
          </div><strong class="financial-bar-value financial-${tone}">${escapeHtml(money(amount))}</strong></div>`;
    }).join("");
}
