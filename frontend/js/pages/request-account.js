import { api } from "../api.js";
import { requireFields, setAlert } from "../validation.js";

const form = document.querySelector("#requestForm");
const alertBox = document.querySelector("#alert");

form?.addEventListener("submit", async (event) => {
  event.preventDefault();
  setAlert(alertBox, "");

  const missing = requireFields(form, ["firstName", "lastName", "email", "address", "dateOfBirth"]);
  if (missing) {
    setAlert(alertBox, await api.getErrorMessage("ACCOUNT_REQUEST_REQUIRED_FIELDS", missing));
    return;
  }

  try {
    await api.requestAccount({
      firstName: form.firstName.value.trim(),
      lastName: form.lastName.value.trim(),
      email: form.email.value.trim(),
      address: form.address.value.trim(),
      dateOfBirth: form.dateOfBirth.value
    });
    setAlert(alertBox, "Your access request was submitted for administrator review.", "success");
    form.reset();
  } catch (error) {
    setAlert(alertBox, error.message || "Unable to submit request.");
  }
});
