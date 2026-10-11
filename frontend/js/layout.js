import { api } from "./api.js";
import { clearSession, getSession, setSession, roleLabel } from "./auth.js";

export function initializeLayout(activePage = "") {
  const user = getSession();
  const PROFILE_UPLOAD_ENABLED = false; //set to true when Supabase storage is setup

  const nameEl = document.querySelector("[data-user-name]");
  const roleEl = document.querySelector("[data-user-role]");
  const avatarEl = document.querySelector("[data-user-avatar]");
  const uploadButton = document.querySelector("[data-profile-upload]");
  const profileDialog = document.querySelector("#profile-picture-dialog");
  const choosePictureButton = document.querySelector("#choose-profile-picture");
  const cancelPictureButton = document.querySelector("#cancel-profile-picture");
  const fileInput = document.querySelector("#profile-picture-input");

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
