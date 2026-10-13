import { api } from "../api.js";
import { requireSession } from "../auth.js";
import { initializeLayout } from "../layout.js";
import { setAlert } from "../validation.js";

requireSession();
initializeLayout("users");

const form = document.querySelector("#emailForm");
const alertBox = document.querySelector("#alert");
const query = new URLSearchParams(window.location.search);
const id = query.get("id");
const recipient = document.querySelector("#recipient");

async function load() {
  const users = await api.getUsers();
  const user = users.find(u => String(u.id) === String(id)) || users[0];
  if (!user) return;
  recipient.textContent = `${user.firstName} ${user.lastName} — ${user.email}`;
  form.dataset.userId = user.id;
}

form?.addEventListener("submit", async (event) => {
  event.preventDefault();
  setAlert(alertBox, "");

  if (!form.subject.value.trim() || !form.message.value.trim()) {
    setAlert(alertBox, "Enter both a subject and message.");
    return;
  }

  try {
    await api.sendEmailToUser(form.dataset.userId, form.subject.value.trim(), form.message.value.trim());
    setAlert(alertBox, "Email submitted successfully.", "success");
    form.subject.value = "";
    form.message.value = "";
  } catch (error) {
    setAlert(alertBox, error.message);
  }
});

load();
