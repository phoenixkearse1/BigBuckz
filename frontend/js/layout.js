import { api } from "./api.js";
import { clearSession, getSession, setSession, roleLabel } from "./auth.js";

export function initializeLayout(activePage = "") {
  const user = getSession();
  const PROFILE_UPLOAD_ENABLED = true; // Supabase Storage is configured

  const nameEl = document.querySelector("[data-user-name]");
  const roleEl = document.querySelector("[data-user-role]");
  const avatarEl = document.querySelector("[data-user-avatar]");
  const uploadButton = document.querySelector("[data-profile-upload]");
  const profileDialog = document.querySelector("#profile-picture-dialog");
  const choosePictureButton = document.querySelector("#choose-profile-picture");
  const cancelPictureButton = document.querySelector("#cancel-profile-picture");
  const fileInput = document.querySelector("#profile-picture-input");

  // Keep shared navigation and branding consistent across every authenticated page.
  const primaryNav = document.querySelector(".sidebar .nav");
  if (primaryNav) {
    const dashboardLink = primaryNav.querySelector('a[href="dashboard.html"]');

    if (!primaryNav.querySelector('a[href="accounts.html"]')) {
      const chartLink = document.createElement("a");
      chartLink.href = "accounts.html";
      chartLink.dataset.page = "accounts";
      chartLink.innerHTML = "▤ Chart of Accounts";

      if (dashboardLink) {
        dashboardLink.insertAdjacentElement("afterend", chartLink);
      } else {
        primaryNav.prepend(chartLink);
      }
    }

    if (!primaryNav.querySelector('a[href="journal-entry.html"]')) {
      const journalLink = document.createElement("a");
      journalLink.href = "journal-entry.html";
      journalLink.dataset.page = "journal";
      journalLink.innerHTML = "≡ Journalizing";

      const chartLink = primaryNav.querySelector('a[href="accounts.html"]');
      if (chartLink) {
        chartLink.insertAdjacentElement("afterend", journalLink);
      } else if (dashboardLink) {
        dashboardLink.insertAdjacentElement("afterend", journalLink);
      } else {
        primaryNav.prepend(journalLink);
      }
    }
  }

  // Jagged market-style Big Buckz mark.
  document.querySelectorAll(".brand-mark").forEach(mark => {
    mark.innerHTML = `
      <svg viewBox="0 0 36 22" aria-hidden="true" focusable="false">
        <polyline points="2,18 9,11 14,15 22,6 27,10 34,2"
                  fill="none" stroke="currentColor" stroke-width="3"
                  stroke-linecap="round" stroke-linejoin="round"></polyline>
      </svg>
    `;
  });

  const topbar = document.querySelector(".topbar");
  if (topbar && !topbar.querySelector(".sprint2-top-calendar")) {
    const calendarWrap = document.createElement("div");
    calendarWrap.className = "sprint2-top-calendar";

    const calendar = document.createElement("input");
    calendar.type = "date";
    calendar.className = "top-calendar";
    calendar.title = "Open calendar";
    calendar.setAttribute("aria-label", "Calendar");

    const now = new Date();
    calendar.value = [
      now.getFullYear(),
      String(now.getMonth() + 1).padStart(2, "0"),
      String(now.getDate()).padStart(2, "0")
    ].join("-");

    calendarWrap.append(calendar);

    const mobileButton = topbar.querySelector("[data-mobile-menu]");
    if (mobileButton) {
      mobileButton.insertAdjacentElement("afterend", calendarWrap);
    } else {
      topbar.prepend(calendarWrap);
    }

    // Sprint 2 explicitly requires the logged-in user's name at the top left.
    const identity = document.createElement("div");
    identity.className = "sprint2-top-identity";
    identity.textContent = user
      ? `${user.firstName || ""} ${user.lastName || ""}`.trim() || user.username
      : "User";
    calendarWrap.insertAdjacentElement("afterend", identity);

    // Sprint 2 also requires quick buttons to other services at the top of each page.
    const serviceNav = document.createElement("nav");
    serviceNav.className = "sprint2-service-nav";
    serviceNav.setAttribute("aria-label", "Software services");
    serviceNav.innerHTML = `
      <a class="btn btn-secondary btn-sm" href="accounts.html">Chart of Accounts</a>
      <a class="btn btn-secondary btn-sm" href="journal-entry.html">Journalizing</a>
    `;
    const userMenu = topbar.querySelector(".user-menu");
    if (userMenu) {
      userMenu.insertAdjacentElement("beforebegin", serviceNav);
    } else {
      topbar.append(serviceNav);
    }

    const helpDialog = document.createElement("dialog");
    helpDialog.className = "help-dialog";
    helpDialog.innerHTML = `
      <div class="help-dialog-header">
        <div>
          <h2>Big Buckz Help</h2>
          <p class="muted">Quick help organized by software topic.</p>
        </div>
        <button type="button" class="btn btn-secondary" data-help-close>Close</button>
      </div>

      <div class="help-topics">
        <section>
          <h3>Chart of Accounts</h3>
          <p>Create and maintain accounts, search and filter the chart, open account details, review event history, and open an account ledger.</p>
        </section>
        <section>
          <h3>Account maintenance</h3>
          <p>Administrators can add, edit, deactivate, and reactivate accounts. Managers and accountants have view access.</p>
        </section>
        <section>
          <h3>Reports</h3>
          <p>Use report pages to filter data and print or save reports as PDF from the browser print dialog.</p>
        </section>
        <section>
          <h3>Journalizing</h3>
          <p>Journal entry preparation, approval, posting, and source-document features belong to Sprint 3.</p>
        </section>
        <section>
          <h3>Ledger</h3>
          <p>Click an account in the Chart of Accounts to open its ledger. Sprint 3 will populate posted journal activity and running balances.</p>
        </section>
        <section>
          <h3>User management</h3>
          <p>Administrators can manage users and pending access requests from the user-management pages.</p>
        </section>
      </div>
    `;

    document.body.append(helpDialog);

    document.querySelector("[data-help-open]")?.addEventListener("click", () => helpDialog.showModal());
    helpDialog.querySelector("[data-help-close]")?.addEventListener("click", () => helpDialog.close());
    helpDialog.addEventListener("click", event => {
      if (event.target === helpDialog) helpDialog.close();
    });
  }


  const sidebarBottom = document.querySelector(".sidebar-bottom.nav");
  if (sidebarBottom && !sidebarBottom.querySelector("[data-help-open]")) {
    const helpLink = document.createElement("a");
    helpLink.href = "javascript:void(0)";
    helpLink.setAttribute("data-help-open", "");
    helpLink.innerHTML = "❔ Help";
    helpLink.title = "Open Big Buckz help";
    
    helpLink.addEventListener("click", () => {
    const helpDialog = document.querySelector(".help-dialog");
    if (helpDialog) {
      helpDialog.showModal();
    }
});

    const signOut = sidebarBottom.querySelector("[data-logout]");
    if (signOut) {
      signOut.insertAdjacentElement("beforebegin", helpLink);
    } else {
      sidebarBottom.append(helpLink);
    }
  }

  // Built-in browser tooltips for buttons/controls without one already.
  document.querySelectorAll("button, a.btn").forEach(control => {
    if (!control.title) {
      const label = control.textContent.trim().replace(/\s+/g, " ");
      if (label) control.title = label;
    }
  });

  if (uploadButton && profileDialog) {
    uploadButton.addEventListener("click", () => {
      profileDialog.showModal();
    });
  }


  if (choosePictureButton && fileInput) {
    choosePictureButton.addEventListener("click", () => {
      fileInput.click();
    });
  }

  if (fileInput) {
    fileInput.addEventListener("change", async () => {
      const selectedFile = fileInput.files[0];

      if (!selectedFile) {
        return;
      }

      const allowedTypes = [
        "image/jpeg",
        "image/png",
        "image/webp"
      ];

      const maxSize = 10 * 1024 * 1024;

      if (!allowedTypes.includes(selectedFile.type)) {
        alert("Please select a JPG, PNG, or WebP image.");
        fileInput.value = "";
        return;
      }

      if (selectedFile.size > maxSize) {
        alert("Your image must be smaller than 10 MB.");
        fileInput.value = "";
        return;
      }

      const previewUrl = URL.createObjectURL(selectedFile);

      if (avatarEl) {
        avatarEl.textContent = "";
        avatarEl.style.backgroundImage = `url("${previewUrl}")`;
        avatarEl.style.backgroundSize = "cover";
        avatarEl.style.backgroundPosition = "center";
      }


      if (profileDialog) {
        profileDialog.close();
      }
      
      if (PROFILE_UPLOAD_ENABLED) {
        try {
          const result = await api.uploadProfilePicture(selectedFile);

          // Update the logged-in user's saved profile picture
          const currentUser = getSession();

          if (currentUser && result.profileImageUrl) {
            setSession({
              ...currentUser,
              profileImageUrl: result.profileImageUrl
           });
          }

          console.log("Profile picture saved:", result.profileImageUrl);
        } catch (error) {
          console.error("Profile picture upload failed:", error);
          alert("Your profile picture could not be saved.");
       }
      }
      
    });
  }

  if (cancelPictureButton && profileDialog) {
    cancelPictureButton.addEventListener("click", () => {
      profileDialog.close();
    });
  }
  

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
