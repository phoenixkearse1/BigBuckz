import { api } from "../api.js";
import { requireSession, roleLabel } from "../auth.js";
import { initializeLayout } from "../layout.js";
import { setAlert } from "../validation.js";

requireSession();
initializeLayout("users");

const tbody = document.querySelector("#usersBody");
const searchInput = document.querySelector("#search");
const roleFilter = document.querySelector("#roleFilter");
const statusFilter = document.querySelector("#statusFilter");
const alertBox = document.querySelector("#alert");

let users = [];

function badgeClass(status) {
  return `badge badge-${String(status).toLowerCase()}`;
}

function render() {
  const search = searchInput.value.toLowerCase();
  const role = roleFilter.value;
  const status = statusFilter.value;

  const filtered = users.filter(u => {
    const haystack = `${u.firstName} ${u.lastName} ${u.email} ${u.username}`.toLowerCase();
    return (!search || haystack.includes(search))
      && (!role || u.role === role)
      && (!status || u.accountStatus === status);
  });

  tbody.innerHTML = filtered.map(u => `
    <tr>
      <td>
        <div class="user-cell">
          <div class="avatar">${u.firstName[0]}${u.lastName[0]}</div>
          <div>
            <strong>${u.firstName} ${u.lastName}</strong>
            <div class="small muted">${u.username}</div>
          </div>
        </div>
      </td>
      <td>${u.email}</td>
      <td>${roleLabel(u.role)}</td>
      <td><span class="${badgeClass(u.accountStatus)}">${u.accountStatus}</span></td>
      <td>${u.createdAt || "—"}</td>
      <td>
        <div class="actions">
          <a class="btn btn-secondary btn-sm" href="user-form.html?id=${u.id}">Edit</a>
          ${u.accountStatus === "ACTIVE"
            ? `<button class="btn btn-secondary btn-sm" data-action="deactivate" data-id="${u.id}">Deactivate</button>
               <button class="btn btn-danger btn-sm" data-action="suspend" data-id="${u.id}">Suspend</button>`
            : `<button class="btn btn-success btn-sm" data-action="activate" data-id="${u.id}">Activate</button>`}
          <a class="btn btn-secondary btn-sm" href="email-user.html?id=${u.id}">Email</a>
        </div>
      </td>
    </tr>
  `).join("");

  if (!filtered.length) {
    tbody.innerHTML = `<tr><td colspan="6"><div class="empty-state">No users match the selected filters.</div></td></tr>`;
  }
}

async function refresh() {
  try {
    users = await api.getUsers();
    render();
  } catch (error) {
    setAlert(alertBox, error.message);
  }
}

[searchInput, roleFilter, statusFilter].forEach(el => el?.addEventListener("input", render));

tbody?.addEventListener("click", async (event) => {
  const button = event.target.closest("button[data-action]");
  if (!button) return;

  const id = button.dataset.id;
  const action = button.dataset.action;

  try {
    if (action === "activate") {
      await api.activateUser(id);
      setAlert(alertBox, "User activated.", "success");
    }
    if (action === "deactivate") {
      if (!confirm("Deactivate this user?")) return;
      await api.deactivateUser(id);
      setAlert(alertBox, "User deactivated.", "success");
    }
    if (action === "suspend") {
      window.location.href = `suspend-user.html?id=${id}`;
      return;
    }
    await refresh();
  } catch (error) {
    setAlert(alertBox, error.message);
  }
});

refresh();
