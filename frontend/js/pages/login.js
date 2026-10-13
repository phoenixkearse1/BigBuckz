import { api } from "../api.js";
import { setSession } from "../auth.js";
import { setAlert } from "../validation.js";

const form = document.querySelector("#loginForm");
const alertBox = document.querySelector("#alert");

form?.addEventListener("submit", async (event) => {
  event.preventDefault();
  setAlert(alertBox, "");

  const username = form.username.value.trim();
  const password = form.password.value;

  if (!username || !password) {
    setAlert(alertBox, await api.getErrorMessage("LOGIN_REQUIRED_FIELDS", "Enter your username and password."));
    return;
  }

  const submit = form.querySelector("button[type='submit']");
  submit.disabled = true;
  submit.textContent = "Signing in...";

  try {
    const user = await api.login(username, password);
    setSession(user);
    window.location.href = "pages/dashboard.html";
  } catch (error) {
    setAlert(alertBox, error.message || "Unable to sign in.");
  } finally {
    submit.disabled = false;
    submit.textContent = "Sign In";
  }
});
