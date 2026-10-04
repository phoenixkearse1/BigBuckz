import { clearSession, getSession, roleLabel } from "./auth.js";

export function initializeLayout(activePage = "") {
  const user = getSession();

  const nameEl = document.querySelector("[data-user-name]");
  const roleEl = document.querySelector("[data-user-role]");
  const avatarEl = document.querySelector("[data-user-avatar]");

  if (user) {
    const fullName = `${user.firstName || ""} ${user.lastName || ""}`.trim() || user.username;
    if (nameEl) nameEl.textContent = fullName;
    if (roleEl) roleEl.textContent = roleLabel(user.role);
    if (avatarEl) {
      avatarEl.textContent = `${user.firstName?.[0] || ""}${user.lastName?.[0] || ""}`.toUpperCase() || "U";
    }
  }

  document.querySelectorAll(".nav a[data-page]").forEach(link => {
    if (link.dataset.page === activePage) link.classList.add("active");
  });

  document.querySelectorAll("[data-logout]").forEach(btn => {
    btn.addEventListener("click", () => {
      clearSession();
      window.location.href = "../index.html";
    });
  });

  const menuButton = document.querySelector("[data-mobile-menu]");
  const sidebar = document.querySelector(".sidebar");
  if (menuButton && sidebar) {
    menuButton.addEventListener("click", () => sidebar.classList.toggle("open"));
  }
}
