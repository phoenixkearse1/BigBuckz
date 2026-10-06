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


function toOffsetDateTime(date, endOfDay = false) {
  const [year, month, day] = date.split("-").map(Number);

  const localDate = new Date(
    year, month - 1, day,
    endOfDay ? 23 : 0,
    endOfDay ? 59 : 0,
    endOfDay ? 59 : 0
  );

  const offsetMinutes = -localDate.getTimezoneOffset();
  const sign = offsetMinutes >= 0 ? "+" : "-";
  const hours = String(
    Math.floor(Math.abs(offsetMinutes) / 60)
  ).padStart(2, "0");
  const minutes = String(
    Math.abs(offsetMinutes) % 60
  ).padStart(2, "0");

  return `${date}T${endOfDay ? "23:59:59" : "00:00:00"}${sign}${hours}:${minutes}`;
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
    await api.suspendUser(
      id, 
      toOffsetDateTime(start),
      toOffsetDateTime(end, true)
    );
    setAlert(alertBox, "User suspension saved.", "success");
  } catch (error) {
    setAlert(alertBox, error.message);
  }
});

load();
