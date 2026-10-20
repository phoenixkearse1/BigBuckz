import { api } from "../api.js";
import { getSession, requireSession } from "../auth.js";
import { initializeLayout } from "../layout.js";
import { setAlert } from "../validation.js";

requireSession();
initializeLayout("accounts");

const user = getSession();
const id = new URLSearchParams(location.search).get("id");

const alertBox = document.querySelector("#alert");
const body = document.querySelector("#eventsBody");
const edit = document.querySelector("#editAccountLink");
const ledger = document.querySelector("#viewLedgerLink");
const deact = document.querySelector("#deactivateAccount");
const react = document.querySelector("#reactivateAccount");

const isAdmin = user?.role === "ADMIN";

document.querySelectorAll(".admin-only").forEach(element => {
  if (!isAdmin) element.classList.add("hidden");
});

const money = value =>
  `$${Number(value ?? 0).toLocaleString("en-US", {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  })}`;

const set = (selector, value) => {
  document.querySelector(selector).textContent = value ?? "—";
};

const date = value => value ? new Date(value).toLocaleString() : "—";

const eventLabels = {
  account_name: "Account Name",
  account_number: "Account Number",
  account_description: "Description",
  normal_side: "Normal Side",
  category_id: "Category ID",
  subcategory_id: "Subcategory ID",
  initial_balance: "Opening Balance",
  debit: "Debit",
  credit: "Credit",
  balance: "Current Balance",
  display_order: "Display Order",
  statement: "Financial Statement",
  comment: "Comment",
  active: "Status"
};

const escapeHtml = value =>
  String(value)
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;")
    .replaceAll("'", "&#039;");

function prettyEventData(value) {
  if (!value) return '<div class="muted">—</div>';

  let data;
  try {
    data = typeof value === "string" ? JSON.parse(value) : value;
  } catch {
    return `<div>${escapeHtml(value)}</div>`;
  }

  return Object.entries(data)
    .map(([key, rawValue]) => {
      const label =
        eventLabels[key] ||
        key.replaceAll("_", " ").replace(/\b\w/g, character => character.toUpperCase());

      let displayValue = rawValue ?? "—";

      if (key === "active") {
        displayValue = rawValue ? "Active" : "Inactive";
      }

      if (["initial_balance", "debit", "credit", "balance"].includes(key) && rawValue != null) {
        displayValue = money(rawValue);
      }

      return `
        <div class="event-field">
          <strong>${escapeHtml(label)}:</strong>
          <span>${escapeHtml(displayValue)}</span>
        </div>
      `;
    })
    .join("");
}

function render(account) {
  set("#detailAccountNumber", account.accountNumber);
  set("#detailAccountName", account.accountName);
  set("#detailCategory", account.category);
  set("#detailSubcategory", account.subcategory);
  set("#detailNormalSide", account.normalSide);
  set("#detailStatement", account.statement);
  set("#detailInitialBalance", money(account.initialBalance));
  set("#detailDebit", money(account.debit));
  set("#detailCredit", money(account.credit));
  set("#detailBalance", money(account.balance));
  set("#detailDisplayOrder", account.displayOrder);
  set("#detailStatus", account.active ? "ACTIVE" : "INACTIVE");
  set("#detailDateAdded", date(account.dateAdded));
  set(
    "#detailCreatedBy",
    account.createdByUsername
      ? `${account.createdByUsername} (User ID ${account.createdByUserId ?? "—"})`
      : `User ID ${account.createdByUserId ?? "—"}`
  );
  set("#detailDescription", account.accountDescription || "—");
  set("#detailComment", account.comment || "—");

  edit.href = `account-form.html?id=${account.accountId}`;
  if (ledger) ledger.href = `ledger.html?id=${account.accountId}`;

  deact.classList.toggle("hidden", !account.active);
  react.classList.toggle("hidden", account.active);
}

function events(rows) {
  body.innerHTML = rows
    .map(event => `
      <tr>
        <td>${event.eventId ?? "—"}</td>
        <td>${event.eventType ?? "—"}</td>
        <td>${event.changedByUsername ?? event.changedByUserId ?? "—"}</td>
        <td>${date(event.changedAt)}</td>
        <td>
          <details>
            <summary>View</summary>
            <div class="event-data">${prettyEventData(event.beforeData)}</div>
          </details>
        </td>
        <td>
          <details>
            <summary>View</summary>
            <div class="event-data">${prettyEventData(event.afterData)}</div>
          </details>
        </td>
      </tr>
    `)
    .join("");

  if (!rows.length) {
    body.innerHTML = `
      <tr>
        <td colspan="6">
          <div class="empty-state">No account events found.</div>
        </td>
      </tr>
    `;
  }
}

async function refresh() {
  if (!id) {
    setAlert(alertBox, "No account was selected.");
    return;
  }

  try {
    const [account, eventRows] = await Promise.all([
      api.getAccount(id),
      api.getAccountEvents(id)
    ]);

    render(account);
    events(eventRows);
  } catch (error) {
    setAlert(alertBox, error.message || "Unable to load account details.");
  }
}

deact.addEventListener("click", async () => {
  if (!confirm("Deactivate this account? Accounts with a balance greater than zero cannot be deactivated.")) return;

  try {
    await api.deactivateAccount(id);
    await refresh();
  } catch (error) {
    setAlert(alertBox, error.message || "Unable to deactivate account.");
  }
});

react.addEventListener("click", async () => {
  try {
    await api.reactivateAccount(id);
    await refresh();
  } catch (error) {
    setAlert(alertBox, error.message || "Unable to reactivate account.");
  }
});

refresh();
