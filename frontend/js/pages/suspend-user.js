import { api } from "../api.js";
import { requireSession } from "../auth.js";
import { initializeLayout } from "../layout.js";
import { setAlert } from "../validation.js";

requireSession();
initializeLayout("users");

const form = document.querySelector("#suspendForm");
const alertBox = document.querySelector("#alert");
const query = new URLSearchParams(window.location.search);
const id = query.get("id");
const userName = document.querySelector("#targetUser");

async function load() {
  const users = await api.getUsers();
  const user = users.find(u => String(u.id) === String(id));
  if (!user) {
    setAlert(alertBox, "User not found.");
    return;
  }
  userName.textContent = `${user.firstName} ${user.lastName} (${user.username})`;
}

form?.addEventListener("submit", async (event) => {
  event.preventDefault();
  setAlert(alertBox, "");

  const start = form.suspensionStart.value;
  const end = form.suspensionEnd.value;

  if (!start || !end) {
    setAlert(alertBox, "Select both a start date and an expiry date.");
    return;
  }
  if (end < start) {
    setAlert(alertBox, "Expiry date cannot be before the start date.");
    return;
  }

  try {
    // HTML date inputs return YYYY-MM-DD, while the backend expects OffsetDateTime.
    // Treat the selected dates as local calendar days: start at 12:00 AM and
    // expire at 11:59:59.999 PM, then send ISO-8601 timestamps with an offset.
    const startDateTime = new Date(`${start}T00:00:00`).toISOString();
    const endDateTime = new Date(`${end}T23:59:59.999`).toISOString();

    await api.suspendUser(id, startDateTime, endDateTime);
    setAlert(alertBox, "User suspension saved.", "success");
  } catch (error) {
    setAlert(alertBox, error.message);
  }
});

load();
