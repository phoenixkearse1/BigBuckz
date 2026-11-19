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
	try {
		const users = await api.getUsers();
		recipient.replaceChildren();
		const placeholder = document.createElement("option");
		placeholder.value = "";
		placeholder.textContent = "Select a recipient";
		recipient.append(placeholder);
		for (const user of users) {
			const option = document.createElement("option");
			option.value = String(user.id);
			option.textContent = `${user.firstName} ${user.lastName} — ${user.email}`;
			recipient.append(option);
		}
		// User Management provides an explicit id. Never silently email users[0].
		if (id) {
			const selected = users.find(user => String(user.id) === String(id));
			if (selected) recipient.value = String(selected.id);
			else setAlert(alertBox, "The selected user could not be found. Please choose a recipient.");
		}
		if (!users.length) setAlert(alertBox, "No email recipients are available.");
		submitButton.disabled = !recipient.value;
	} catch (error) {
		recipient.replaceChildren();
		const placeholder = document.createElement("option");
		placeholder.value = "";
		placeholder.textContent = "Unable to load users";
		recipient.append(placeholder);
		submitButton.disabled = true;
		setAlert(alertBox, error.message || "Unable to load email recipients.");
	}
}
recipient.addEventListener("change", () => {
	submitButton.disabled = !recipient.value;
});
form?.addEventListener("submit", async (event) => {
	event.preventDefault();
	setAlert(alertBox, "");
	if (!recipient.value) {
		setAlert(alertBox, "Please select a recipient before sending an email.");
		return;
	}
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
		await api.sendEmailToUser(recipient.value, form.subject.value.trim(), form.message.value.trim());
		setAlert(alertBox, "Email submitted successfully.", "success");
		form.subject.value = "";
		form.message.value = "";
	}
	catch (error) {
		setAlert(alertBox, error.message);
	}
	finally {
		if (submitButton) {
			submitButton.disabled = false;
			submitButton.classList.remove("btn-loading");
			submitButton.innerHTML = originalButtonContent;
		}
	}
});
load();
