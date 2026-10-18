import { api } from "../api.js";
import { requireSession } from "../auth.js";
import { initializeLayout } from "../layout.js";
import { setAlert } from "../validation.js";

requireSession();
initializeLayout("accounts");

const id = new URLSearchParams(location.search).get("id");
const alertBox = document.querySelector("#alert");
const detailsLink = document.querySelector("#detailsLink");

const money = value =>
  `$${Number(value ?? 0).toLocaleString("en-US", {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  })}`;

async function loadLedgerAccount() {
  if (!id) {
    setAlert(alertBox, "No account was selected.");
    return;
  }

  try {
    const account = await api.getAccount(id);

    document.querySelector("#ledgerAccountName").textContent = account.accountName ?? "—";
    document.querySelector("#ledgerAccountNumber").textContent = account.accountNumber ?? "—";
    document.querySelector("#ledgerAccountBalance").textContent = money(account.balance);
    detailsLink.href = `account-details.html?id=${account.accountId}`;
  } catch (error) {
    setAlert(alertBox, error.message || "Unable to load account ledger.");
  }
}

loadLedgerAccount();
