import { api } from "../api.js";
import { requireSession } from "../auth.js";
import { initializeLayout } from "../layout.js";

requireSession();
initializeLayout("reports");

const tbody = document.querySelector("#reportBody");
const totals = document.querySelector("#reportTotals");
const searchInput = document.querySelector("#reportSearch");
const statusFilter = document.querySelector("#statusFilter");
const printButton = document.querySelector("#printReport");

let items = [];

function render() {
  const search = (searchInput?.value || "").toLowerCase();
  const status = statusFilter?.value || "";
  const filtered = items.filter(r => {
    const haystack = `${r.firstName} ${r.lastName} ${r.email}`.toLowerCase();
    return (!search || haystack.includes(search)) && (!status || r.requestStatus === status);
  });

  tbody.innerHTML = filtered.map(r => `
    <tr>
      <td>${r.firstName} ${r.lastName}</td>
      <td>${r.email}</td>
      <td><span class="badge badge-${String(r.requestStatus).toLowerCase()}">${r.requestStatus}</span></td>
      <td>${r.createdAt || "—"}</td>
      <td>${r.reviewedAt || "—"}</td>
    </tr>
  `).join("");

  if (!filtered.length) tbody.innerHTML = '<tr><td colspan="5"><div class="empty-state">No requests match the selected filters.</div></td></tr>';
  totals.textContent = `${filtered.length} displayed / ${items.length} total requests`;
}

async function load() {
  items = await api.getAllRequestsReport();
  render();
}

[searchInput, statusFilter].forEach(el => el?.addEventListener("input", render));
printButton?.addEventListener("click", () => window.print());
load();
