/**
 * Cross-page error visibility. Application pages use different legacy containers;
 * this observer attaches one dismiss control and focuses newly displayed errors.
 */
const errorSelectors = [
  ".alert-error", ".journal-error", ".journal-notice-error",
  "[id$='Error']", "[id$='error']", "#alert"
].join(",");
const seenMessages = new WeakMap();
let scheduled = false;
let initialized = false;

function isError(node) {
  if (node.classList.contains("hidden")) return false;
  if (node.closest("[hidden], .hidden")) return false;
  if (node.id === "alert" && !node.classList.contains("alert-error")) return false;
  const style = getComputedStyle(node);
  if (style.display === "none" || style.visibility === "hidden") return false;
  return Boolean(node.textContent.replace("×", "").trim());
}

function updateErrors() {
  scheduled = false;
  let firstNew = null;
  document.querySelectorAll(errorSelectors).forEach(node => {
    if (!isError(node)) { seenMessages.delete(node); return; }
    let dismiss = node.querySelector(":scope > .bb-error-dismiss");
    if (!dismiss) {
      dismiss = document.createElement("button");
      dismiss.type = "button";
      dismiss.className = "bb-error-dismiss";
      dismiss.setAttribute("aria-label", "Dismiss error message");
      dismiss.textContent = "×";
      dismiss.addEventListener("click", () => {
        node.classList.add("hidden");
        seenMessages.delete(node);
      });
      node.append(dismiss);
    }
    const message = Array.from(node.childNodes)
      .filter(n => n !== dismiss)
      .map(n => n.textContent || "").join("").trim();
    if (seenMessages.get(node) === message) return;
    seenMessages.set(node, message);
    node.setAttribute("role", "alert");
    if (!firstNew) firstNew = node;
  });
  if (firstNew) {
    firstNew.setAttribute("tabindex", "-1");
    firstNew.scrollIntoView({ behavior: "smooth", block: "start" });
    firstNew.focus({ preventScroll: true });
  }
}
function schedule() {
  if (scheduled) return;
  scheduled = true;
  queueMicrotask(updateErrors);
}
export function initializeErrorExperience() {
  if (initialized) return;
  if (!document.body) {
    document.addEventListener('DOMContentLoaded', initializeErrorExperience, { once: true });
    return;
  }
  initialized = true;
  new MutationObserver(schedule).observe(document.body, {
    subtree: true, childList: true, characterData: true,
    attributes: true, attributeFilter: ["class"]
  });
  schedule();
}
