import { api } from "../api.js";
import { requireSession, roleLabel } from "../auth.js";
import { initializeLayout } from "../layout.js";

requireSession();
initializeLayout("reports");

const tbody = document.querySelector("#reportBody");
const totals = document.querySelector("#reportTotals");

const searchInput = document.querySelector("#reportSearch");
const roleFilter = document.querySelector("#reportRoleFilter");
const statusFilter = document.querySelector("#reportStatusFilter");
const downloadPdf = document.querySelector("#downloadPdf");

let users = [];

function render() {
  const search = searchInput.value.toLowerCase();
  const role = roleFilter.value;
  const status = statusFilter.value;

  const filtered = users.filter(user => {
    const searchableText =
      `${user.username} ${user.firstName} ${user.lastName} ${user.email}`.toLowerCase();

    return (
      (!search || searchableText.includes(search)) &&
      (!role || user.role === role) &&
      (!status || user.accountStatus === status)
    );
  });

  tbody.innerHTML = filtered.map(user => `
    <tr>
      <td>${user.username}</td>
      <td>${user.firstName} ${user.lastName}</td>
      <td>${user.email}</td>
      <td>${roleLabel(user.role)}</td>
      <td>${user.accountStatus}</td>
      <td>${user.createdAt || "—"}</td>
    </tr>
  `).join("");

  if (!filtered.length) {
    tbody.innerHTML = `
      <tr>
        <td colspan="6">
          <div class="empty-state">
            No users match the selected filters.
          </div>
        </td>
      </tr>
    `;
  }

  totals.textContent =
    `${filtered.length} user${filtered.length === 1 ? "" : "s"}`;
}

async function load() {
  users = await api.getUsersReport();
  render();
}

searchInput?.addEventListener("input", render);
roleFilter?.addEventListener("change", render);
statusFilter?.addEventListener("change", render);

downloadPdf?.addEventListener("click", () => {
  window.print();
});

load();