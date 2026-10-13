import { api } from "../api.js";
import { passwordIsValid, validatePassword, setAlert } from "../validation.js";

const form = document.querySelector("#resetForm");
const passwordInput = form?.newPassword;
const confirmInput = form?.confirmPassword;
const alertBox = document.querySelector("#alert");

const userId = sessionStorage.getItem("bb_reset_user_id");
const resetToken = sessionStorage.getItem("bb_reset_token");
const verified = sessionStorage.getItem("bb_security_verified");

if (!userId || !resetToken || verified !== "true") {
  window.location.href = "forgot-password.html";
}

const ruleEls = {
  minLength: document.querySelector("[data-rule='minLength']"),
  startsWithLetter: document.querySelector("[data-rule='startsWithLetter']"),
  hasLetter: document.querySelector("[data-rule='hasLetter']"),
  hasNumber: document.querySelector("[data-rule='hasNumber']"),
  hasSpecial: document.querySelector("[data-rule='hasSpecial']")
};

function updateRules() {
  const result = validatePassword(passwordInput.value);
  for (const [key, valid] of Object.entries(result)) {
    ruleEls[key]?.classList.toggle("valid", valid);
  }
}

passwordInput?.addEventListener("input", updateRules);

form?.addEventListener("submit", async (event) => {
  event.preventDefault();
  setAlert(alertBox, "");

  const password = passwordInput.value;

  if (!passwordIsValid(password)) {
    setAlert(alertBox, "Your password does not satisfy all Sprint 1 password requirements.");
    return;
  }

  if (password !== confirmInput.value) {
    setAlert(alertBox, "Passwords do not match.");
    return;
  }

  try {
    await api.resetPassword(Number(userId), resetToken, password);
    sessionStorage.removeItem("bb_reset_user_id");
    sessionStorage.removeItem("bb_security_questions");
    sessionStorage.removeItem("bb_security_verified");
    sessionStorage.removeItem("bb_reset_token");
    setAlert(alertBox, "Password reset successfully. You can return to login.", "success");
    form.reset();
    updateRules();
  } catch (error) {
    setAlert(alertBox, error.message || "Unable to reset password.");
  }
});
