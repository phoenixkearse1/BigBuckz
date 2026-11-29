import { api } from "../api.js";
import { requireSession } from "../auth.js";
import { initializeLayout } from "../layout.js";
import { journalApi } from "../journal-api.js";
import { mountFinancialDashboard } from "../dashboard-financial.js";
const user = requireSession();
initializeLayout("dashboard");
if (user) {
	if (user.role !== "MANAGER") document.querySelector(".sidebar [data-page=trial]")?.remove();
	if (user.role === "ADMIN") {
		document.querySelector(".sidebar [data-page=journal]")?.remove();
		document.querySelector(".sprint2-service-nav a[href=\"journal-entry.html\"]")?.remove();
	}
	if (["ADMIN", "MANAGER", "ACCOUNTANT"].includes(user.role)) mountFinancialDashboard(document.querySelector("#financialDashboard"));
}
const greeting = document.querySelector("#greeting");
const summary = document.querySelector("#dashboardSummary");
const content = document.querySelector("#dashboardContent");
const errorBox = document.querySelector("#dashboardError");
const escapeHtml = value => String(value ?? "").replace(/[&<>"']/g, character => ({
	"&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
})[character]);
const accountLink = (account, label) => `<a class="account-ledger-link" href="ledger.html?id=${encodeURIComponent(account.accountId)}">${escapeHtml(label)}</a>`;
const money = value => `$${Number(value ?? 0).toLocaleString("en-US", {
	minimumFractionDigits: 2,
	maximumFractionDigits: 2
})}`;
function showError(error) {
	errorBox.textContent = error?.message || "Unable to load dashboard data.";
	errorBox.classList.remove("hidden");
}
function statCard(label, value, help) {
	return `
		<div class="card stat-card">
			<div class="stat-label">${label}</div>
			<div class="stat-value">${value}</div>
			<div class="small muted">${help}</div>
		</div>
	`;
}
function journalRows(rows, emptyMessage) {
	if (!rows.length) {
		return `<tr><td colspan="6"><div class="empty-state">${emptyMessage}</div></td></tr>`;
	}
	return rows.slice(0, 8).map(journal => `
		<tr>
			<td>#${journal.id}</td>
			<td>${journal.entryDate || "—"}</td>
			<td>${escapeHtml(journal.description || "—")}</td>
			<td><span class="journal-status ${journal.status}">${journal.status}</span></td>
			<td>${money(journal.totalDebits)}</td>
			<td><a class="btn btn-secondary btn-sm" href="journal-detail.html?id=${journal.id}">View</a></td>
		</tr>
	`).join("");
}
async function loadAdminDashboard() {
	summary.textContent = "Review user access, pending requests, and administrative reports.";
	const [users, requests, expiredPasswords] = await Promise.all([
		api.getUsers(),
		api.getRequests(),
		api.getExpiredPasswordsReport()
	]);
	const activeCount = users.filter(item => item.accountStatus === "ACTIVE").length;
	const suspendedCount = users.filter(item => item.accountStatus === "SUSPENDED").length;
	content.innerHTML = `
		<div class="stat-grid">
			${statCard("Active Users", activeCount, "Currently active accounts")}
			${statCard("Pending Requests", requests.length, "Require administrator review")}
			${statCard("Suspended Users", suspendedCount, "Currently suspended accounts")}
			${statCard("Expired Passwords", expiredPasswords.length, "Passwords currently expired")}
		</div>

		<div class="admin-grid">
			<section class="card card-pad">
				<h2>Administrator Actions</h2>
				<p class="muted">Manage users and account-access requests.</p>
				<div class="quick-actions">
					<a class="btn btn-primary" href="user-form.html">Add User</a>
					<a class="btn btn-secondary" href="pending-requests.html">Review Requests</a>
					<a class="btn btn-secondary" href="report-users.html">User Reports</a>
					<a class="btn btn-secondary" href="accounts.html">Chart of Accounts</a>
				</div>
			</section>
		</div>
	`;
}
async function loadManagerDashboard() {
	summary.textContent = "Review pending journals, monitor journal status, and open posted accounting activity.";
	const [pending, approved, rejected, accounts] = await Promise.all([
		journalApi.getJournals({ status: "PENDING", limit: 100, offset: 0 }),
		journalApi.getJournals({ status: "APPROVED", limit: 100, offset: 0 }),
		journalApi.getJournals({ status: "REJECTED", limit: 100, offset: 0 }),
		api.getAccounts({ active: "true" })
	]);
	content.innerHTML = `
		<div class="stat-grid">
			${statCard("Pending Review", pending.length, "Journals waiting for manager action")}
			${statCard("Approved", approved.length, "Approved journals posted to ledgers")}
			${statCard("Rejected", rejected.length, "Journals returned for correction")}
			${statCard("Active Accounts", accounts.length, "Accounts available for journalizing")}
		</div>

		<section class="card mt-2">
			<div class="card-pad page-heading">
				<div>
					<h2>Pending Journal Reviews</h2>
					<p class="muted">Open a pending journal to approve or reject it.</p>
				</div>
				<a class="btn btn-secondary" href="journals.html">View Journal Status</a>
			</div>
			<div class="table-wrap">
				<table class="table">
					<thead>
						<tr>
							<th>ID</th>
							<th>Date</th>
							<th>Description</th>
							<th>Status</th>
							<th>Amount</th>
							<th>Action</th>
						</tr>
					</thead>
					<tbody>${journalRows(pending, "No journals are waiting for review.")}</tbody>
				</table>
			</div>
		</section>

		<div class="admin-grid">
			<section class="card card-pad">
				<h2>Quick Actions</h2>
				<div class="quick-actions">
					<a class="btn btn-primary" href="journal-entry.html">Create Journal Entry</a>
					<a class="btn btn-secondary" href="journals.html">Journal Status</a>
					<a class="btn btn-secondary" href="accounts.html">Chart of Accounts / Ledgers</a>
				</div>
			</section>
		</div>
	`;
}
async function loadAccountantDashboard() {
	summary.textContent = "Prepare journals and review current account balances and posted ledger activity.";
	const [pending, approved, rejected, accounts] = await Promise.all([
		journalApi.getJournals({ status: "PENDING", limit: 100, offset: 0 }),
		journalApi.getJournals({ status: "APPROVED", limit: 100, offset: 0 }),
		journalApi.getJournals({ status: "REJECTED", limit: 100, offset: 0 }),
		api.getAccounts({ active: "true" })
	]);
	const accountRows = accounts.slice(0, 10).map(account => `
		<tr>
			<td>${accountLink(account, account.accountNumber)}</td>
			<td>${accountLink(account, account.accountName)}</td>
			<td>${escapeHtml(account.categoryName || account.category || "—")}</td>
			<td class="money">${money(account.balance)}</td>
			<td><a class="btn btn-secondary btn-sm" href="ledger.html?id=${account.accountId}">Open Ledger</a></td>
		</tr>
	`).join("");
	content.innerHTML = `
		<div class="stat-grid">
			${statCard("Pending", pending.length, "Submitted journals awaiting manager review")}
			${statCard("Approved", approved.length, "Approved journals posted to ledgers")}
			${statCard("Rejected", rejected.length, "Journals needing correction")}
			${statCard("Active Accounts", accounts.length, "Accounts available for journalizing")}
		</div>

		<div class="admin-grid">
			<section class="card card-pad">
				<h2>Journal Actions</h2>
				<div class="quick-actions">
					<a class="btn btn-primary" href="journal-entry.html">Create Journal Entry</a>
					<a class="btn btn-secondary" href="journals.html">View Journal Status</a>
					<a class="btn btn-secondary" href="accounts.html">Open Chart of Accounts</a>
				</div>
			</section>
		</div>

		<section class="card mt-2">
			<div class="card-pad page-heading">
				<div>
					<h2>Current Account Balances</h2>
					<p class="muted">Open an account ledger to see approved journal postings and running balances.</p>
				</div>
				<a class="btn btn-secondary" href="accounts.html">View All Accounts</a>
			</div>
			<div class="table-wrap">
				<table class="table">
					<thead>
						<tr>
							<th>Number</th>
							<th>Account</th>
							<th>Category</th>
							<th>Balance</th>
							<th>Ledger</th>
						</tr>
					</thead>
					<tbody>${accountRows || '<tr><td colspan="5"><div class="empty-state">No active accounts available.</div></td></tr>'}</tbody>
				</table>
			</div>
		</section>
	`;
}
async function loadDashboard() {
	if (!user)
		return;
	greeting.textContent = `Welcome back, ${user.firstName || user.username}!`;
	try {
		if (user.role === "ADMIN") {
			await loadAdminDashboard();
		}
		else if (user.role === "MANAGER") {
			await loadManagerDashboard();
		}
		else if (user.role === "ACCOUNTANT") {
			await loadAccountantDashboard();
		}
		else {
			summary.textContent = "Your dashboard is not available for this role.";
		}
	}
	catch (error) {
		console.error("Unable to load dashboard data.", error);
		showError(error);
	}
}
loadDashboard();
