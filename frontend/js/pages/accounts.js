import { api } from "../api.js";
import { getSession, requireSession } from "../auth.js";
import { initializeLayout } from "../layout.js";
import { setAlert } from "../validation.js";

requireSession();
initializeLayout("accounts");

const user = getSession();

const alertBox = document.querySelector("#alert");
const tbody = document.querySelector("#accountsBody");
const q = document.querySelector("#accountSearch");
const category = document.querySelector("#categoryFilter");
const subcategory = document.querySelector("#subcategoryFilter");
const active = document.querySelector("#activeFilter");
const min = document.querySelector("#minBalanceFilter");
const max = document.querySelector("#maxBalanceFilter");

const isAdmin = user?.role === "ADMIN";

document.querySelectorAll(".admin-only").forEach(element => {
  if (!isAdmin) element.classList.add("hidden");
});

const money = value =>
  Number(value ?? 0).toLocaleString("en-US", {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  });

const label = (item, type) =>
  type === "category"
    ? item.categoryName ?? item.category_name ?? item.name ?? item.category ?? ""
    : item.subcategoryName ?? item.subcategory_name ?? item.name ?? item.subcategory ?? "";

async function initFilters() {
  const [categories, subcategories] = await Promise.all([
    api.getAccountCategories(),
    api.getAccountSubcategories()
  ]);

  category.innerHTML =
    '<option value="">Category: All</option>' +
    categories
      .map(item => `<option value="${label(item, "category")}">${label(item, "category")}</option>`)
      .join("");

  subcategory.innerHTML =
    '<option value="">Subcategory: All</option>' +
    subcategories
      .map(item => `<option value="${label(item, "subcategory")}">${label(item, "subcategory")}</option>`)
      .join("");
}

async function load() {
  try {
    const rows = await api.getAccounts({
      q: q.value.trim(),
      category: category.value,
      subcategory: subcategory.value,
      active: active.value,
      minBalance: min.value,
      maxBalance: max.value
    });

    tbody.innerHTML = rows
      .map(account => `
        <tr class="account-row" data-id="${account.accountId}">
          <td>${account.accountNumber ?? "—"}</td>
          <td>
            <a class="account-ledger-link" href="ledger.html?id=${account.accountId}">
              <strong>${account.accountName ?? "—"}</strong>
            </a>
            <div class="small muted">${account.accountDescription ?? ""}</div>
          </td>
          <td>${account.category ?? "—"}</td>
          <td>${account.subcategory ?? "—"}</td>
          <td>${account.normalSide ?? "—"}</td>
          <td>$${money(account.balance)}</td>
          <td>
            <span class="badge ${account.active ? "badge-active" : "badge-inactive"}">
              ${account.active ? "ACTIVE" : "INACTIVE"}
            </span>
          </td>
          ${
            isAdmin
              ? `
                <td>
                  <div class="actions">
                    <a class="btn btn-edit btn-sm" href="account-form.html?id=${account.accountId}">
                      Edit
                    </a>
                    <a class="btn btn-secondary btn-sm" href="account-details.html?id=${account.accountId}">
                      Details
                    </a>
                  </div>
                </td>
              `
              : ""
          }
        </tr>
      `)
      .join("");

    if (!rows.length) {
      tbody.innerHTML = `
        <tr>
          <td colspan="${isAdmin ? 8 : 7}">
            <div class="empty-state">No accounts match the selected filters.</div>
          </td>
        </tr>
      `;
    }
  } catch (error) {
    setAlert(alertBox, error.message || "Unable to load accounts.");
  }
}

let timer;

q.addEventListener("input", () => {
  clearTimeout(timer);
  timer = setTimeout(load, 250);
});

[category, subcategory, active, min, max].forEach(element => {
  element.addEventListener("change", load);
});

document.querySelector("#clearFilters").addEventListener("click", () => {
  [q, min, max].forEach(element => {
    element.value = "";
  });

  [category, subcategory, active].forEach(element => {
    element.value = "";
  });

  load();
});

tbody.addEventListener("click", event => {
  if (event.target.closest("a,button")) return;

  const row = event.target.closest(".account-row");
  if (row) location.href = `ledger.html?id=${row.dataset.id}`;
});

(async () => {
  try {
    await initFilters();
    await load();
  } catch (error) {
    setAlert(alertBox, error.message || "Unable to initialize Chart of Accounts.");
  }
})();
