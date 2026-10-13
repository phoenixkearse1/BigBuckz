import { api } from "./api.js";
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
      if (user.profileImageUrl) {
        avatarEl.textContent = "";
        avatarEl.style.backgroundImage = `url("${user.profileImageUrl}")`;
        avatarEl.style.backgroundSize = "cover";
        avatarEl.style.backgroundPosition = "center";
      } else {
        avatarEl.textContent = `${user.firstName?.[0] || ""}${user.lastName?.[0] || ""}`.toUpperCase() || "U";
      }
    }
  }

  document.querySelectorAll(".nav a[data-page]").forEach(link => {
    if (link.dataset.page === activePage) link.classList.add("active");
  });

  document.querySelectorAll("[data-logout]").forEach(btn => {
    btn.addEventListener("click", async () => {
      try {
        await api.logout();
      } catch (error) {
        console.warn("Backend logout failed; clearing local session anyway.", error);
      } finally {
        clearSession();
        window.location.href = "../index.html";
      }
    });
  });

  const menuButton = document.querySelector("[data-mobile-menu]");
  const sidebar = document.querySelector(".sidebar");
  if (menuButton && sidebar) {
    menuButton.addEventListener("click", () => sidebar.classList.toggle("open"));
  }
}
