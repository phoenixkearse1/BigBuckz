import { api } from "../api.js";
import { requireSession, roleLabel } from "../auth.js";
import { initializeLayout } from "../layout.js";

requireSession();
initializeLayout("reports");

const tbody = document.querySelector("#reportBody");
const totals = document.querySelector("#reportTotals");
const searchInput = document.querySelector("#reportSearch");
const roleFilter = document.querySelector("#roleFilter");
const statusFilter = document.querySelector("#statusFilter");
const printButton = document.querySelector("#printReport");

let users = [];

function render() {
  const search = (searchInput?.value || "").toLowerCase();
  const role = roleFilter?.value || "";
  const status = statusFilter?.value || "";

  const filtered = users.filter(u => {
    const haystack = `${u.username} ${u.firstName} ${u.lastName} ${u.email}`.toLowerCase();
    return (!search || haystack.includes(search))
      && (!role || u.role === role)
      && (!status || u.accountStatus === status);
  });

  tbody.innerHTML = filtered.map(u => `
    <tr>
      <td>${u.username}</td>
      <td>${u.firstName} ${u.lastName}</td>
      <td>${u.email}</td>
      <td>${roleLabel(u.role)}</td>
      <td>${u.accountStatus}</td>
      <td>${u.createdAt || "—"}</td>
    </tr>
  `).join("");

  if (!filtered.length) {
    tbody.innerHTML = `<tr><td colspan="6"><div class="empty-state">No users match the selected filters.</div></td></tr>`;
  }

  totals.textContent = `${filtered.length} displayed / ${users.length} total users`;
}

async function load() {
  users = await api.getUsersReport();
  render();
}

[searchInput, roleFilter, statusFilter].forEach(el => el?.addEventListener("input", render));
printButton?.addEventListener("click", () => window.print());

load();
