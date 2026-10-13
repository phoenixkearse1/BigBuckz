import { api } from "../api.js";
import { requireSession, roleLabel } from "../auth.js";
import { initializeLayout } from "../layout.js";

requireSession();
initializeLayout("reports");

const tbody = document.querySelector("#reportBody");
const totals = document.querySelector("#reportTotals");

async function load() {
  const users = await api.getExpiredPasswordsReport();

  tbody.innerHTML = users.map(u => `
    <tr>
      <td>${u.username}</td>
      <td>${u.firstName} ${u.lastName}</td>
      <td>${u.email}</td>
      <td>${roleLabel(u.role)}</td>
      <td>${u.passwordExpiresAt || "—"}</td>
      <td><span class="badge badge-inactive">Expired</span></td>
    </tr>
  `).join("");

  if (!users.length) {
    tbody.innerHTML = `<tr><td colspan="6"><div class="empty-state">No expired passwords.</div></td></tr>`;
  }

  totals.textContent = `${users.length} expired password${users.length === 1 ? "" : "s"}`;
}

load();
