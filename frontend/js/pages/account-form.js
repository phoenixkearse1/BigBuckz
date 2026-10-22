import { api } from "../api.js";
import { getSession, requireSession } from "../auth.js";
import { initializeLayout } from "../layout.js";
import { setAlert } from "../validation.js";

requireSession();
initializeLayout("accounts");

const user = getSession();
const form = document.querySelector("#accountForm");
const alertBox = document.querySelector("#alert");
const categorySelect = document.querySelector("#categoryId");
const subcategorySelect = document.querySelector("#subcategoryId");
const saveButton = document.querySelector("#saveAccount");
const accountNumberHint = document.querySelector("#accountNumberHint");
const classificationDefaultHint = document.querySelector("#classificationDefaultHint");
const initialBalanceInput = document.querySelector("#initialBalance");
const balanceInput = document.querySelector("#balance");
const balanceHelp = document.querySelector("#balanceHelp");
const advancedSection = document.querySelector(".account-advanced");
const id = new URLSearchParams(location.search).get("id");
const editing = Boolean(id);

let categories = [];

if (user?.role !== "ADMIN") {
  setAlert(alertBox, "Only Administrators can add or edit accounts.");
  form.querySelectorAll("input, select, textarea, button").forEach(element => {
    element.disabled = true;
  });
}

const categoryId = item => item.id ?? item.categoryId ?? item.category_id;
const categoryName = item =>
  item.category_name ?? item.categoryName ?? item.name ?? item.category ?? "";
const subcategoryId = item => item.id ?? item.subcategoryId ?? item.subcategory_id;
const subcategoryName = item =>
  item.subcategory_name ?? item.subcategoryName ?? item.name ?? item.subcategory ?? "";

const categoryDefaultNormalSide = item =>
  item?.default_normal_side ?? item?.defaultNormalSide ?? "";
const categoryDefaultStatement = item =>
  item?.default_statement ?? item?.defaultStatement ?? "";

function statementLabel(value) {
  const normalized = String(value || "").toUpperCase();
  if (normalized === "BS") return "Balance Sheet";
  if (normalized === "IS") return "Income Statement";
  return value || "not specified";
}

function selectedCategory() {
  return categories.find(item => String(categoryId(item)) === String(categorySelect.value));
}

function updateCategoryGuidance() {
  const item = selectedCategory();

  if (!item) {
    accountNumberHint.textContent = "Choose a category to see the allowed number range.";
    classificationDefaultHint.textContent = "Select a category to see its automatic accounting defaults.";
    return;
  }

  const start = item.number_range_start ?? item.numberRangeStart;
  const end = item.number_range_end ?? item.numberRangeEnd;
  const name = categoryName(item);

  if (start != null && end != null) {
    accountNumberHint.textContent = `${name} accounts use numbers ${start}–${end}.`;
  } else {
    const prefixes = { Asset: 1, Liability: 2, Equity: 3, Revenue: 4, Expense: 5 };
    accountNumberHint.textContent = prefixes[name]
      ? `${name} account numbers must be exactly three digits and start with ${prefixes[name]}.`
      : "Use an account number allowed by the selected category.";
  }

  const normalSide = categoryDefaultNormalSide(item);
  const statement = statementLabel(categoryDefaultStatement(item));
  classificationDefaultHint.textContent =
    `Automatic defaults for ${name}: Normal Side = ${normalSide || "not specified"}; Financial Statement = ${statement}.`;
}

async function loadCategories(selected = "") {
  categories = await api.getAccountCategories();
  categorySelect.innerHTML =
    '<option value="">Select category</option>' +
    categories.map(item => {
      const value = categoryId(item);
      const isSelected = String(value) === String(selected) ? "selected" : "";
      return `<option value="${value}" ${isSelected}>${categoryName(item)}</option>`;
    }).join("");
  updateCategoryGuidance();
}

async function loadSubcategories(categoryValue, selected = "") {
  if (!categoryValue) {
    subcategorySelect.innerHTML = '<option value="">Select subcategory</option>';
    return;
  }

  const rows = await api.getAccountSubcategories(categoryValue);
  subcategorySelect.innerHTML =
    '<option value="">Select subcategory</option>' +
    rows.map(item => {
      const value = subcategoryId(item);
      const isSelected = String(value) === String(selected) ? "selected" : "";
      return `<option value="${value}" ${isSelected}>${subcategoryName(item)}</option>`;
    }).join("");
}

categorySelect.addEventListener("change", async () => {
  updateCategoryGuidance();
  try {
    await loadSubcategories(categorySelect.value);
  } catch (error) {
    setAlert(alertBox, error.message || "Unable to load subcategories.");
  }
});

// Sprint 2 account maintenance: keep current balance aligned with the opening
// balance when the opening balance is manually changed. Sprint 3 ledger posting
// can replace this behavior once balances are transaction-driven.
initialBalanceInput?.addEventListener("input", () => {
  balanceInput.value = initialBalanceInput.value || "0.00";
});

const optionalText = value => String(value ?? "").trim() || null;
const money = value => String(value ?? "").trim() === "" ? null : Number(value);

function buildPayload() {
  return {
    accountName: form.accountName.value.trim(),
    // Preserve the literal input so decimal/exponent/alphanumeric-like formats
    // cannot be normalized into a valid integer before backend validation.
    accountNumber: form.accountNumber.value.trim(),
    accountDescription: form.accountDescription.value.trim(),
    normalSide: optionalText(form.normalSide.value),
    categoryId: Number(form.categoryId.value),
    subcategoryId: Number(form.subcategoryId.value),
    initialBalance: money(form.initialBalance.value),
    debit: money(form.debit.value),
    credit: money(form.credit.value),
    balance: money(form.balance.value),
    displayOrder: Number(form.displayOrder.value),
    statement: optionalText(form.statement.value),
    comment: optionalText(form.comment.value)
  };
}

function validateCategoryNumber() {
  const item = selectedCategory();
  if (!item) return true;

  const raw = form.accountNumber.value.trim();
  if (!/^[1-5][0-9]{2}$/.test(raw)) {
    setAlert(alertBox, "Account number must be exactly three digits, starting with 1–5.");
    return false;
  }
  const value = Number(form.accountNumber.value);
  const rawStart = item.number_range_start ?? item.numberRangeStart;
  const rawEnd = item.number_range_end ?? item.numberRangeEnd;
  const start = rawStart == null ? null : Number(rawStart);
  const end = rawEnd == null ? null : Number(rawEnd);
  const name = categoryName(item);

  if (start != null && end != null && Number.isFinite(start) && Number.isFinite(end) && (value < start || value > end)) {
    setAlert(alertBox, `Account number must be between ${start} and ${end} for ${name} accounts.`);
    return false;
  }

  const prefixes = { Asset: "1", Liability: "2", Equity: "3", Revenue: "4", Expense: "5" };
  if (prefixes[name] && !String(value).startsWith(prefixes[name])) {
    setAlert(alertBox, `Account number must start with ${prefixes[name]} for ${name} accounts.`);
    return false;
  }

  return true;
}

function fill(account) {
  for (const key of [
    "accountName", "accountNumber", "accountDescription", "normalSide",
    "initialBalance", "debit", "credit", "balance", "displayOrder",
    "statement", "comment"
  ]) {
    const field = form.elements.namedItem(key);
    if (field) field.value = account[key] ?? "";
  }

  balanceHelp.textContent = "For Sprint 2 account maintenance, changing the opening balance also updates the current balance.";
  advancedSection.open = true;
}

form.addEventListener("reset", () => {
  // Wait until the browser applies the reset values before restoring helper state.
  queueMicrotask(() => {
    if (!editing) {
      balanceInput.value = initialBalanceInput.value || "0.00";
      subcategorySelect.innerHTML = '<option value="">Select subcategory</option>';
      updateCategoryGuidance();
      advancedSection.open = false;
    }
  });
});

form.addEventListener("submit", async event => {
  event.preventDefault();
  setAlert(alertBox, "");

  if (user?.role !== "ADMIN" || !form.reportValidity() || !validateCategoryNumber()) return;

  saveButton.disabled = true;
  saveButton.textContent = "Saving...";

  try {
    const result = editing
      ? await api.updateAccount(id, buildPayload())
      : await api.createAccount(buildPayload());
    location.href = `account-details.html?id=${result?.accountId ?? id}`;
  } catch (error) {
    setAlert(alertBox, error.message || "Unable to save account.");
  } finally {
    saveButton.disabled = false;
    saveButton.textContent = "Save Account";
  }
});

(async () => {
  try {
    if (editing) {
      document.querySelector("#formHeading").textContent = "Edit Account";
      const account = await api.getAccount(id);
      await loadCategories(account.categoryId);
      await loadSubcategories(account.categoryId, account.subcategoryId);
      fill(account);
      // Select elements are populated asynchronously; explicitly retain their
      // loaded values before allowing an existing account to be edited.
      categorySelect.value = String(account.categoryId);
      subcategorySelect.value = String(account.subcategoryId);
      updateCategoryGuidance();
    } else {
      await loadCategories();
      balanceInput.value = initialBalanceInput.value || "0.00";
    }
  } catch (error) {
    setAlert(alertBox, error.message || "Unable to load account form.");
  }
})();
