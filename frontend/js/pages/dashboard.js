import { requireSession } from "../auth.js";
import { initializeLayout } from "../layout.js";

const user = requireSession();
if (user) {
  initializeLayout("dashboard");
  const greeting = document.querySelector("#greeting");
  if (greeting) greeting.textContent = `Welcome back, ${user.firstName || user.username}!`;
}
