import { journalReference } from "../journal-reference.js";
import { requireSession } from "../auth.js";
import { initializeLayout } from "../layout.js";
import { escapeHtml, dateTime, reportRequest, exportRows } from "../report-utils.js";

requireSession();
initializeLayout("events");
const $ = id => document.getElementById(id);
let rows = [], displayed = [], offset = 0, hasMore = false;
const pageSize = 500;
function filters() { return { source: $("sourceFilter").value, from: $("fromFilter").value, to: $("toFilter").value, offset, limit: pageSize }; }
function parseSnapshot(data) {
  if (data == null || data === "") return null;
  try { return typeof data === "string" ? JSON.parse(data) : data; }
  catch { return null; }
}
export function changedSnapshotKeys(beforeRaw, afterRaw) {
  const before = parseSnapshot(beforeRaw), after = parseSnapshot(afterRaw);
  const isObject = value => value !== null && typeof value === "object" && !Array.isArray(value);
  if (!isObject(before) && isObject(after)) return Object.keys(after);
  if (isObject(before) && !isObject(after)) return Object.keys(before);
  if (!isObject(before) || !isObject(after)) return [];
  return [...new Set([...Object.keys(before), ...Object.keys(after)])]
    .filter(key => JSON.stringify(before[key]) !== JSON.stringify(after[key]));
}
function displaySnapshot(data, keys = [], side = "before") {
  if (data == null || data === "") return "—";
  const obj = parseSnapshot(data);
  if (!obj || Array.isArray(obj) || typeof obj !== "object")
    return escapeHtml(typeof data === "string" ? data : JSON.stringify(data, null, 2));
  return Object.entries(obj).map(([key,value]) => {
    const json = JSON.stringify(value, null, 2) ?? "null";
    const valueHtml = escapeHtml(json);
    const contents = escapeHtml(JSON.stringify(key)) + ": " + valueHtml;
    return keys.includes(key)
      ? `<span class="audit-value-${side}">${contents}</span>`
      : `<span class="audit-value-unchanged">${contents}</span>`;
  }).join("");
}
function render() {
	const action = $("actionFilter").value.trim().toLowerCase();
	const actor = $("actorFilter").value.trim().toLowerCase();
	const search = $("searchFilter").value.trim().toLowerCase();
	displayed = rows.filter(r =>
		(!action || String(r.action).toLowerCase().includes(action)) &&
		(!actor || String(r.changedByUsername || "").toLowerCase().includes(actor) || String(r.changedByUserId || "").includes(actor)) &&
		(!search || [r.source,r.action,r.entityType,r.entityId,r.accountName,r.accountId,r.journalId,r.beforeData,r.afterData]
			.some(x => String(x ?? "").toLowerCase().includes(search)))
	);
	$("reportBody").innerHTML = displayed.length ? displayed.map(r => `<tr>
		<td>${escapeHtml(dateTime(r.changedAt))}</td><td>${escapeHtml(r.source)}</td>
		<td>${escapeHtml(r.action)}</td>
		<td>${r.accountId ? `<a href="ledger.html?id=${encodeURIComponent(r.accountId)}">${escapeHtml(r.accountName || r.accountId)}</a>` : escapeHtml(r.accountName || "—")}</td>
		<td>${escapeHtml(r.entityType)} #${escapeHtml(r.entityId)}</td>
		<td>${escapeHtml(r.changedByUsername || r.changedByUserId || "—")}</td>
		<td>${r.journalId ? `<a href="journal-detail.html?id=${encodeURIComponent(r.journalId)}">${escapeHtml(journalReference(r.journalId))}</a>` : "—"}</td>
		<td><details><summary>Before</summary><pre class="report-detail">${displaySnapshot(r.beforeData, changedSnapshotKeys(r.beforeData, r.afterData), "before")}</pre></details></td>
		<td><details><summary>After</summary><pre class="report-detail">${displaySnapshot(r.afterData, changedSnapshotKeys(r.beforeData, r.afterData), "after")}</pre></details></td>
	</tr>`).join("") : '<tr><td colspan="9">No events match these filters.</td></tr>';
	$("summary").textContent = `${displayed.length} displayed event(s)${hasMore ? " | More available" : ""}`;
	$("more").classList.toggle("hidden", !hasMore);
}
async function load(reset = true) {
	if (reset) { rows = []; offset = 0; }
	$("reportError").classList.add("hidden");
	try {
		const page = await reportRequest("/api/reports/events", filters());
		rows.push(...page); offset += page.length; hasMore = page.length === pageSize; render();
	} catch(e) { $("reportError").textContent = e.message; $("reportError").classList.remove("hidden"); }
}
$("apply").addEventListener("click", () => load(true));
$("more").addEventListener("click", () => load(false));
["actionFilter","actorFilter","searchFilter"].forEach(id => $(id).addEventListener("input", render));
$("clear").addEventListener("click", () => {
	["sourceFilter","actionFilter","actorFilter","fromFilter","toFilter","searchFilter"].forEach(id => $(id).value = "");
	load(true);
});
const exported = () => displayed.map(r => ({
	"Event Time":r.changedAt, "Source":r.source, "Action":r.action, "Entity Type":r.entityType,
	"Entity ID":r.entityId, "Account ID":r.accountId, "Account Name":r.accountName,
	"Journal ID":r.journalId, "User ID":r.changedByUserId, "Username":r.changedByUsername,
	"Before":r.beforeData, "After":r.afterData
}));
$("csv").addEventListener("click", () => exportRows(exported(), "bigbuckz-accounting-event-log", "csv"));
$("json").addEventListener("click", () => exportRows(exported(), "bigbuckz-accounting-event-log", "json"));
$("print").addEventListener("click", () => window.print());
load();
