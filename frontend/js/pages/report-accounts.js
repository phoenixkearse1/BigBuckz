import { api } from "../api.js";
import { requireSession } from "../auth.js";
import { initializeLayout } from "../layout.js";
import { setAlert } from "../validation.js";

requireSession();
initializeLayout("accounts");

const alertBox = document.querySelector("#alert");
const body = document.querySelector("#reportBody");
const total = document.querySelector("#reportTotals");
const q = document.querySelector("#reportSearch");
const cat = document.querySelector("#reportCategory");
const sub = document.querySelector("#reportSubcategory");
const active = document.querySelector("#reportActive");
const min = document.querySelector("#reportMinBalance");
const max = document.querySelector("#reportMaxBalance");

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

  cat.innerHTML =
    '<option value="">Category: All</option>' +
    categories
      .map(item => `<option value="${label(item, "category")}">${label(item, "category")}</option>`)
      .join("");

  sub.innerHTML =
    '<option value="">Subcategory: All</option>' +
    subcategories
      .map(item => `<option value="${label(item, "subcategory")}">${label(item, "subcategory")}</option>`)
      .join("");
}

async function load() {
  try {
    const rows = await api.getAccounts({
      q: q.value.trim(),
      category: cat.value,
      subcategory: sub.value,
      active: active.value,
      minBalance: min.value,
      maxBalance: max.value
    });

    body.innerHTML = rows
      .map(account => `
        <tr>
          <td>${account.accountNumber ?? "—"}</td>
          <td>
            <a class="account-ledger-link" href="ledger.html?id=${account.accountId}">
              ${account.accountName ?? "—"}
            </a>
          </td>
          <td>${account.category ?? "—"}</td>
          <td>${account.subcategory ?? "—"}</td>
          <td>${account.normalSide ?? "—"}</td>
          <td>$${money(account.debit)}</td>
          <td>$${money(account.credit)}</td>
          <td>$${money(account.balance)}</td>
          <td>${account.active ? "ACTIVE" : "INACTIVE"}</td>
        </tr>
      `)
      .join("");

    if (!rows.length) {
      body.innerHTML = `
        <tr>
          <td colspan="9">
            <div class="empty-state">No accounts match the selected filters.</div>
          </td>
        </tr>
      `;
    }

    total.textContent = `${rows.length} account${rows.length === 1 ? "" : "s"}`;
  } catch (error) {
    setAlert(alertBox, error.message || "Unable to load account report.");
  }
}

let timer;

q.addEventListener("input", () => {
  clearTimeout(timer);
  timer = setTimeout(load, 250);
});

[cat, sub, active, min, max].forEach(element => {
  element.addEventListener("change", load);
});

document.querySelector("#printReport").addEventListener("click", () => {
  window.print();
});

(async () => {
  try {
    await initFilters();
    await load();
  } catch (error) {
    setAlert(alertBox, error.message || "Unable to initialize account report.");
  }
})();
