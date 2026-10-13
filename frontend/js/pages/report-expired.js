import { api } from "../api.js";
import { requireSession, roleLabel } from "../auth.js";
import { initializeLayout } from "../layout.js";

requireSession();
initializeLayout("reports");

const tbody = document.querySelector("#reportBody");
const totals = document.querySelector("#reportTotals");
const searchInput = document.querySelector("#reportSearch");
const roleFilter = document.querySelector("#roleFilter");
const printButton = document.querySelector("#printReport");

let users = [];

function render() {
  const search = (searchInput?.value || "").toLowerCase();
  const role = roleFilter?.value || "";

  const filtered = users.filter(u => {
    const haystack = `${u.username} ${u.firstName} ${u.lastName} ${u.email}`.toLowerCase();
    return (!search || haystack.includes(search)) && (!role || u.role === role);
  });

  tbody.innerHTML = filtered.map(u => `
    <tr>
      <td>${u.username}</td>
      <td>${u.firstName} ${u.lastName}</td>
      <td>${u.email}</td>
      <td>${roleLabel(u.role)}</td>
      <td>${u.passwordExpiresAt || "—"}</td>
      <td><span class="badge badge-inactive">Expired</span></td>
    </tr>
  `).join("");

  if (!filtered.length) {
    tbody.innerHTML = `<tr><td colspan="6"><div class="empty-state">No expired passwords match the selected filters.</div></td></tr>`;
  }

  totals.textContent = `${filtered.length} displayed / ${users.length} expired password${users.length === 1 ? "" : "s"}`;
}

async function load() {
  users = await api.getExpiredPasswordsReport();
  render();
}

[searchInput, roleFilter].forEach(el => el?.addEventListener("input", render));
printButton?.addEventListener("click", () => window.print());

load();
