import { api } from "../api.js";
import { requireSession } from "../auth.js";
import { initializeLayout } from "../layout.js";

const user = requireSession();

async function loadDashboard() {
  if (!user) return;

  initializeLayout("dashboard");

  const greeting = document.querySelector("#greeting");
  if (greeting) {
    greeting.textContent = `Welcome back, ${user.firstName || user.username}!`;
  }

  try {
    const [users, requests, expiredPasswords] = await Promise.all([
      api.getUsers(),
      api.getRequests(),
      api.getExpiredPasswordsReport()
    ]);

    const activeCount = users.filter(
      item => item.accountStatus === "ACTIVE"
    ).length;

    const suspendedCount = users.filter(
      item => item.accountStatus === "SUSPENDED"
    ).length;

    document.querySelector("#activeUsersCount").textContent = activeCount;
    document.querySelector("#pendingRequestsCount").textContent = requests.length;
    document.querySelector("#suspendedUsersCount").textContent = suspendedCount;
    document.querySelector("#expiredPasswordsCount").textContent = expiredPasswords.length;
  } catch (error) {
    console.error("Unable to load dashboard statistics.", error);
  }
}

loadDashboard();
