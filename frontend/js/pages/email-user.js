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
const submitButton = form?.querySelector('button[type="submit"]');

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
    setAlert(alertBox, await api.getErrorMessage("EMAIL_REQUIRED_FIELDS", "Select a subject and enter a message."));
    return;
  }

  const originalButtonContent = submitButton?.innerHTML || "Send Email";

  if (submitButton) {
    submitButton.disabled = true;
    submitButton.classList.add("btn-loading");
    submitButton.innerHTML = `
      <span>Sending</span>
      <span class="loading-dots" aria-hidden="true">
        <span></span><span></span><span></span>
      </span>
    `;
  }

  try {
    await api.sendEmailToUser(
      form.dataset.userId,
      form.subject.value.trim(),
      form.message.value.trim()
    );

    setAlert(alertBox, "Email submitted successfully.", "success");
    form.subject.value = "";
    form.message.value = "";
  } catch (error) {
    setAlert(alertBox, error.message);
  } finally {
    if (submitButton) {
      submitButton.disabled = false;
      submitButton.classList.remove("btn-loading");
      submitButton.innerHTML = originalButtonContent;
    }
  }
});

load();
