import { api } from "../api.js";
import { requireSession, roleLabel } from "../auth.js";
import { initializeLayout } from "../layout.js";

requireSession();
initializeLayout("reports");

const tbody = document.querySelector("#reportBody");
const totals = document.querySelector("#reportTotals");

async function load() {
  const users = await api.getUsersReport();

  tbody.innerHTML = users.map(u => `
    <tr>
      <td>${u.username}</td>
      <td>${u.firstName} ${u.lastName}</td>
      <td>${u.email}</td>
      <td>${roleLabel(u.role)}</td>
      <td>${u.accountStatus}</td>
      <td>${u.createdAt || "—"}</td>
    </tr>
  `).join("");

  totals.textContent = `${users.length} total users`;
}

load();
