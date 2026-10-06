import { api } from "../api.js";
import { requireSession } from "../auth.js";
import { initializeLayout } from "../layout.js";

const user = requireSession();
if (user) {
  initializeLayout("dashboard");
  const greeting = document.querySelector("#greeting");
  if (greeting) {
    greeting.textContent = `Welcome back, ${user.firstName || user.username}!`;

  } 

  loadDashboardStats();
  loadRecentActivity();
}

async function loadDashboardStats() {
  try {
    const [users, requests, expiredUsers] = await Promise.all([
      api.getUsers(),
      api.getRequests(),
      api.getExpiredPasswordsReport()
    ]);

    const activeCount = users.filter(
      u => u.accountStatus === "ACTIVE"

    ).length;

    const suspendedCount = users.filter(
      u => u.accountStatus === "SUSPENDED"
    ).length;

    const pendingCount = requests.filter(
      r => r.requestStatus === "PENDING"
    ).length;

    document.querySelector("#activeUsers").textContent =
      activeCount;

    document.querySelector("#suspendedUsers").textContent =
      suspendedCount;

    document.querySelector("#pendingRequests").textContent =
      pendingCount;

    document.querySelector("#expiredPasswords").textContent =
      expiredUsers.length;

  } catch (error) {
    console.error("Failed to load dashboard:", error);
  }
  
}


async function loadRecentActivity() {
  const table = document.querySelector("#recentActivity");

  if (!table) return;

  try {
    const response = await fetch(
      "http://localhost:8080/api/admin/user-requests/recent",
      {
        credentials: "include"
      }
    );

    if (!response.ok) {
      throw new Error(`HTTP ${response.status}`);
    }

    const requests = await response.json();

    table.replaceChildren();

    if (requests.length === 0) {
      const row = table.insertRow();
      const cell = row.insertCell();
      cell.colSpan = 3;
      cell.textContent = "No recent activity.";
      return;
    }

    requests.forEach(request => {
      const row = table.insertRow();

      let action = "Account request submitted";

      if (request.requestStatus === "APPROVED") {
        action = "Account request approved";
      } else if (request.requestStatus === "REJECTED") {
        action = "Account request rejected";
      }

      const name =
        `${request.firstName} ${request.lastName}`;

      row.insertCell().textContent = action;
      row.insertCell().textContent = name;
      row.insertCell().textContent =
        request.requestStatus;
    });

  } catch (error) {
    console.error("Recent activity error:", error);

    table.replaceChildren();

    const row = table.insertRow();
    const cell = row.insertCell();
    cell.colSpan = 3;
    cell.textContent = "Unable to load recent activity.";
  }
}

