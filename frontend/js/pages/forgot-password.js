import { api } from "../api.js";
import { setAlert } from "../validation.js";

const form = document.querySelector("#forgotForm");
const alertBox = document.querySelector("#alert");

form?.addEventListener("submit", async (event) => {
  event.preventDefault();
  setAlert(alertBox, "");

  const email = form.email.value.trim();
  const userId = form.userId.value.trim();

  if (!email || !userId) {
    setAlert(alertBox, await api.getErrorMessage("FORGOT_PASSWORD_REQUIRED_FIELDS", "Enter both your registered email address and user ID."));
    return;
  }

  try {
    const result = await api.forgotPassword(email, userId);
    sessionStorage.setItem("bb_reset_user_id", String(result.userId));
    sessionStorage.setItem("bb_security_questions", JSON.stringify(result.securityQuestions));
    window.location.href = "security-questions.html";
  } catch (error) {
    setAlert(alertBox, error.message || "Unable to verify user.");
  }
});
