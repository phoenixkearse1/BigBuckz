export function setSession(user) {
  sessionStorage.setItem("bb_user", JSON.stringify(user));
}

export function getSession() {
  const raw = sessionStorage.getItem("bb_user");
  return raw ? JSON.parse(raw) : null;
}

export function clearSession() {
  sessionStorage.removeItem("bb_user");
}

export function requireSession() {
  const user = getSession();
  if (!user) {
    window.location.href = "../index.html";
    return null;
  }
  return user;
}

export function roleLabel(role) {
  const labels = {
    ADMIN: "Administrator",
    MANAGER: "Manager",
    ACCOUNTANT: "Accountant"
  };
  return labels[role] || role;
}
