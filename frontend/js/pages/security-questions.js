import { api } from "../api.js";
import { setAlert } from "../validation.js";

const form = document.querySelector("#securityForm");
const container = document.querySelector("#questions");
const alertBox = document.querySelector("#alert");

const userId = sessionStorage.getItem("bb_reset_user_id");
const questions = JSON.parse(sessionStorage.getItem("bb_security_questions") || "[]");

if (!userId || !questions.length) {
  window.location.href = "forgot-password.html";
} else {
  container.innerHTML = questions.map((q, index) => `
    <div class="security-question">
      <label for="answer-${q.id}"><strong>${index + 1}. ${q.question} <span class="required">*</span></strong></label>
      <input class="input mt-1" id="answer-${q.id}" name="answer-${q.id}" autocomplete="off" required>
    </div>
  `).join("");
}

form?.addEventListener("submit", async (event) => {
  event.preventDefault();
  setAlert(alertBox, "");

  const answers = questions.map(q => ({
    securityQuestionId: q.id,
    answer: form.elements[`answer-${q.id}`].value.trim()
  }));

  if (answers.some(a => !a.answer)) {
    setAlert(alertBox, await api.getErrorMessage("SECURITY_QUESTIONS_REQUIRED", "Answer all security questions."));
    return;
  }

  try {
    const result = await api.verifySecurityAnswers(Number(userId), answers);
    if (!result.resetToken) {
      throw new Error("Security answers could not be verified.");
    }

    sessionStorage.setItem("bb_reset_token", result.resetToken);
    sessionStorage.setItem("bb_security_verified", "true");
    window.location.href = "reset-password.html";
  } catch (error) {
    setAlert(alertBox, error.message || "Unable to verify answers.");
  }
});
