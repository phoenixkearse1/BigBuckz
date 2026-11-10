/**
 * Accessible, reusable confirmation prompt.
 * Resolves false on Cancel, Escape, or backdrop click; never mutates data.
 */
export function requestConfirmation({
  title = "Confirm action",
  message,
  confirmLabel = "Confirm",
  destructive = false
}) {
  return new Promise(resolve => {
    const dialog = document.createElement("dialog");
    dialog.className = "bb-confirm-dialog";
    dialog.setAttribute("aria-labelledby", "bb-confirm-title");
    dialog.setAttribute("aria-describedby", "bb-confirm-message");
    dialog.innerHTML = `
      <div class="bb-confirm-body">
        <h2 id="bb-confirm-title"></h2>
        <p id="bb-confirm-message"></p>
        <div class="bb-confirm-actions">
          <button type="button" class="btn btn-secondary" data-confirm-cancel>Cancel</button>
          <button type="button" class="btn ${destructive ? "btn-danger" : "btn-primary"}" data-confirm-accept></button>
        </div>
      </div>`;
    dialog.querySelector("#bb-confirm-title").textContent = title;
    dialog.querySelector("#bb-confirm-message").textContent = message;
    dialog.querySelector("[data-confirm-accept]").textContent = confirmLabel;

    let settled = false;
    const finish = value => {
      if (settled) return;
      settled = true;
      if (dialog.open) dialog.close();
      dialog.remove();
      resolve(value);
    };
    dialog.querySelector("[data-confirm-cancel]").addEventListener("click", () => finish(false));
    dialog.querySelector("[data-confirm-accept]").addEventListener("click", () => finish(true));
    dialog.addEventListener("cancel", e => { e.preventDefault(); finish(false); });
    dialog.addEventListener("click", e => {
      if (e.target === dialog) finish(false);
    });

    document.body.appendChild(dialog);
    dialog.showModal();
    dialog.querySelector("[data-confirm-cancel]").focus();
  });
}
