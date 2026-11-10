import { initializeErrorExperience } from "./error-experience.js";
initializeErrorExperience();
export function validatePassword(password) {
	return {
		minLength: password.length >= 8,
		startsWithLetter: /^[A-Za-z]/.test(password),
		hasLetter: /[A-Za-z]/.test(password),
		hasNumber: /\d/.test(password),
		hasSpecial: /[^A-Za-z0-9]/.test(password)
	};
}
export function passwordIsValid(password) {
	return Object.values(validatePassword(password)).every(Boolean);
}
export function setAlert(element, message, type = "error") {
	if (!element)
		return;
	if (!message) {
		element.className = "alert hidden";
		element.textContent = "";
		return;
	}
	element.className = `alert alert-${type}`;
	element.textContent = message;
}
export function requireFields(form, fieldNames) {
	for (const name of fieldNames) {
		const field = form.elements[name];
		if (!field || !String(field.value || "").trim()) {
			return `Please complete the ${name.replace(/([A-Z])/g, " $1").toLowerCase()} field.`;
		}
	}
	return "";
}
