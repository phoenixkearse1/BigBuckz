import { api } from "../api.js";
import { requireSession } from "../auth.js";
import { initializeLayout } from "../layout.js";
import { setAlert } from "../validation.js";

requireSession();
initializeLayout("requests");

const tbody = document.querySelector("#requestsBody");
const alertBox = document.querySelector("#alert");
let requests = [];

function render() {
  tbody.innerHTML = requests.map(r => `
    <tr>
      <td><strong>${r.firstName} ${r.lastName}</strong></td>
      <td>${r.email}</td>
      <td>${r.address}</td>
      <td>${r.dateOfBirth}</td>
      <td><span class="badge badge-${r.requestStatus.toLowerCase()}">${r.requestStatus}</span></td>
      <td>
        ${r.requestStatus === "PENDING" ? `
          <div class="actions">
            <select class="select" data-role-for="${r.id}" style="width:auto;padding:.45rem .55rem">
              <option value="ACCOUNTANT">Accountant</option>
              <option value="MANAGER">Manager</option>
              <option value="ADMIN">Administrator</option>
            </select>
            <button class="btn btn-success btn-sm" data-action="approve" data-id="${r.id}">Approve</button>
            <button class="btn btn-danger btn-sm" data-action="reject" data-id="${r.id}">Reject</button>
          </div>` : "—"}
      </td>
    </tr>
  `).join("");

  if (!requests.length) {
    tbody.innerHTML = `<tr><td colspan="6"><div class="empty-state">No access requests.</div></td></tr>`;
  }
}

async function refresh() {
  try {
    requests = await api.getRequests();
    render();
  } catch (error) {
    setAlert(alertBox, error.message);
  }
}

tbody?.addEventListener("click", async (event) => {
  const button = event.target.closest("button[data-action]");
  if (!button) return;

  const id = button.dataset.id;
  const action = button.dataset.action;

  try {
    if (action === "approve") {
      const role = document.querySelector(`[data-role-for='${id}']`).value;
      await api.approveRequest(id, role);

      setAlert(
        alertBox,
        "Account approved successfully. Setup email will be provided later.",
        "success"
      );
    } else {
      if (!confirm("Reject this access request?")) return;
      await api.rejectRequest(id);
      setAlert(alertBox, "Request rejected.", "success");
    }
    await refresh();
  } catch (error) {
    setAlert(alertBox, error.message);
  }
});

refresh();
