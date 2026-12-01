import "./tooltips.js";
import { api } from "./api.js";
import { initializeErrorExperience } from "./error-experience.js";
import { clearSession, getSession, setSession, roleLabel } from "./auth.js";
const navIcons = {
	dashboard: `<svg viewBox="0 0 24 24" aria-hidden="true"><rect x="3" y="3" width="7" height="7" rx="1"></rect><rect x="14" y="3" width="7" height="7" rx="1"></rect><rect x="3" y="14" width="7" height="7" rx="1"></rect><rect x="14" y="14" width="7" height="7" rx="1"></rect></svg>`,
	accounts: `<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 5h16v14H4z"></path><path d="M8 5v14M4 10h16M4 14h16"></path></svg>`,
	journal: `<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 4h10l4 4v12H5z"></path><path d="M15 4v5h5M8 13h8M8 17h6"></path></svg>`,
	ledger: `<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 4h16v16H4z"></path><path d="M4 9h16M10 4v16M14 12h3M14 16h3"></path></svg>`,
	reports: `<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 3h14v18H5z"></path><path d="M8 16v-3M12 16V9M16 16v-5"></path></svg>`,
	events: `<svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="9"></circle><path d="M12 7v5l3 2M5.5 5.5 3 8"></path></svg>`,
	admin: `<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 3 20 6v5c0 5-3.4 8.4-8 10-4.6-1.6-8-5-8-10V6z"></path><path d="M9 12h6M12 9v6"></path></svg>`,
	help: `<svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="9"></circle><path d="M9.8 9a2.3 2.3 0 0 1 4.5.7c0 1.7-2.3 2-2.3 3.6M12 17h.01"></path></svg>`,
	signout: `<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M10 4H5v16h5M14 8l4 4-4 4M8 12h10"></path></svg>`,
	users: `<svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="9" cy="8" r="3"></circle><path d="M4 19v-2a5 5 0 0 1 10 0v2M16 7h4M18 5v4"></path></svg>`,
	requests: `<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 4h14v16H5z"></path><path d="M8 9h8M8 13h5M8 17h4"></path></svg>`,
	email: `<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 6h18v12H3z"></path><path d="m4 7 8 6 8-6"></path></svg>`
};

const navLabel = (icon, text) => `<span class="nav-icon">${navIcons[icon]}</span><span>${text}</span>`;

export function initializeLayout(activePage = "") {
	initializeErrorExperience();
	const user = getSession();
	const PROFILE_UPLOAD_ENABLED = true; // Supabase Storage is configured
	const nameEl = document.querySelector("[data-user-name]");
	const roleEl = document.querySelector("[data-user-role]");
	const avatarEl = document.querySelector("[data-user-avatar]");
	const uploadButton = document.querySelector("[data-profile-upload]");
	const profileDialog = document.querySelector("#profile-picture-dialog");
	const choosePictureButton = document.querySelector("#choose-profile-picture");
	const cancelPictureButton = document.querySelector("#cancel-profile-picture");
	const fileInput = document.querySelector("#profile-picture-input");
	const primaryNav = document.querySelector(".sidebar .nav");
	if (primaryNav) {
		primaryNav.innerHTML = `
			<a href="dashboard.html" data-page="dashboard">${navLabel("dashboard", "Dashboard")}</a>
			<a href="accounts.html" data-page="accounts">${navLabel("accounts", "Chart of Accounts")}</a>
			<a href="journals.html" data-page="journals">${navLabel("journal", "Journalizing")}</a>
			<a href="report-ledger.html" data-page="ledger">${navLabel("ledger", "General Ledger")}</a>
			<a href="reports.html" data-page="reports">${navLabel("reports", "Reports")}</a>
			<a href="event-logs.html" data-page="events">${navLabel("events", "Event Logs")}</a>`;
	}

	// Jagged market-style Big Buckz mark.
	document.querySelectorAll(".brand-mark").forEach(mark => {
		mark.innerHTML = `
			<svg viewBox="0 0 36 22" aria-hidden="true" focusable="false">
				<polyline points="2,18 9,11 14,15 22,6 27,10 34,2"
									fill="none" stroke="currentColor" stroke-width="3"
									stroke-linecap="round" stroke-linejoin="round"></polyline>
			</svg>
		`;
	});
	if (user?.role === "ADMIN") primaryNav?.querySelector("[data-page=journals]")?.remove();
	if (primaryNav) {
		const notifications = document.createElement("a");
		notifications.href="notifications.html"; notifications.dataset.page="notifications";
		notifications.innerHTML=navLabel("email","Notifications");
		primaryNav.append(notifications);
		if (["ADMIN","ACCOUNTANT"].includes(user?.role)) {
			const email=document.createElement("a");
			email.href=user.role==="ADMIN"?"email-user.html":"accounts.html?email=1";
			email.dataset.page="email"; email.innerHTML=navLabel("email",user.role==="ADMIN"?"Email Users":"Email about Account");
			primaryNav.append(email);
		}
	}
	const topbar = document.querySelector(".topbar");
	if (topbar && !topbar.querySelector(".sprint2-top-calendar")) {
		const calendarWrap = document.createElement("div");
		calendarWrap.className = "sprint2-top-calendar";
		const calendar = document.createElement("input");
		calendar.type = "date";
		calendar.className = "top-calendar";
		calendar.title = "Open calendar";
		calendar.setAttribute("aria-label", "Calendar");
		const now = new Date();
		calendar.value = [
			now.getFullYear(),
			String(now.getMonth() + 1).padStart(2, "0"),
			String(now.getDate()).padStart(2, "0")
		].join("-");
		calendarWrap.append(calendar);
		const mobileButton = topbar.querySelector("[data-mobile-menu]");
		if (mobileButton) {
			mobileButton.insertAdjacentElement("afterend", calendarWrap);
		}
		else {
			topbar.prepend(calendarWrap);
		}
		// Sprint 2 explicitly requires the logged-in user's name at the top left.
		const identity = document.createElement("div");
		identity.className = "sprint2-top-identity";
		identity.textContent = user
			? `${user.firstName || ""} ${user.lastName || ""}`.trim() || user.username
			: "User";
		calendarWrap.insertAdjacentElement("afterend", identity);
		// Sprint 2 also requires quick buttons to other services at the top of each page.
		const serviceNav = document.createElement("nav");
		serviceNav.className = "sprint2-service-nav";
		serviceNav.setAttribute("aria-label", "Software services");
		serviceNav.innerHTML = `
			<a class="btn btn-secondary btn-sm" href="accounts.html">Chart of Accounts</a>
			<a class="btn btn-secondary btn-sm" href="journals.html">Journalizing</a>
		`;
		if (user?.role === "ADMIN") serviceNav.querySelector("a[href=\"journals.html\"]")?.remove();
		const userMenu = topbar.querySelector(".user-menu");
		if (userMenu) {
			userMenu.insertAdjacentElement("beforebegin", serviceNav);
		}
		else {
			topbar.append(serviceNav);
		}
		const helpDialog = document.createElement("dialog");
		helpDialog.className = "help-dialog";
		helpDialog.innerHTML = `
			<div class="help-dialog-header">
				<div>
					<h2>Big Buckz Help</h2>
					<p class="muted">Choose a topic for workflow details, permissions, and common actions.</p>
				</div>
				<button type="button" class="help-dialog-close" data-help-close aria-label="Close help">×</button>
			</div>

			<div class="help-category-list" role="tablist" aria-label="Help topics">
				<button type="button" class="help-category active" data-help-topic="dashboard">Dashboard</button>
				<button type="button" class="help-category" data-help-topic="accounts">Chart of Accounts</button>
				<button type="button" class="help-category" data-help-topic="journalizing">Journalizing</button>
				<button type="button" class="help-category" data-help-topic="adjustments">Adjusting Entries</button>
				<button type="button" class="help-category" data-help-topic="closing">Closing Entries</button>
				<button type="button" class="help-category" data-help-topic="ledger">General Ledger</button>
				<button type="button" class="help-category" data-help-topic="reports">Financial Reports</button>
				<button type="button" class="help-category" data-help-topic="events">Event Logs</button>
				<button type="button" class="help-category" data-help-topic="documents">Source Documents</button>
				<button type="button" class="help-category" data-help-topic="statuses">Entry Statuses</button>
				<button type="button" class="help-category" data-help-topic="admin">Admin Tools</button>
			</div>

			<div class="help-topic-panels">
				<section class="help-topic-panel" data-help-panel="dashboard">
					<h3>Dashboard</h3>
					<p>The Dashboard is the landing page after sign-in. Use the left navigation or the quick-service buttons at the top to move between accounting areas.</p>
					<ul>
						<li>Your name and role appear in the top bar so you can confirm which permissions are active.</li>
						<li>The calendar is a convenience control and does not automatically change report dates.</li>
						<li>Features that require another role stay unavailable even if they are visible in the navigation.</li>
					</ul>
				</section>
				<section class="help-topic-panel hidden" data-help-panel="accounts">
					<h3>Chart of Accounts</h3>
					<p>The Chart of Accounts lists every account used by Big Buckz. Search by name or number, filter by category, subcategory, status, or balance, and click an account number or name to open its ledger.</p>
					<ul>
						<li>Click supported table headers to sort the visible rows. Click again to reverse the order, then a third time to return to the original order.</li>
						<li>Administrators can add, edit, activate, or deactivate accounts. Managers and Accountants can view accounts and use the related accounting services.</li>
						<li>Use Account Report for a clean report view of the current account list and filters.</li>
					</ul>
				</section>
				<section class="help-topic-panel hidden" data-help-panel="journalizing">
					<h3>Journalizing</h3>
					<p>Journalizing is the main register for journal entries. Use Create Entry to begin a draft, or open a row to view its lines, status, source documents, and review history.</p>
					<ul>
						<li>A valid entry needs at least one debit and one credit, and total debits must equal total credits before submission.</li>
						<li>Accounts already used in another line are removed from the account suggestions. Typing a duplicate account is also rejected.</li>
						<li>Use the status buttons to show All, Pending, Approved, Rejected, or Draft entries. Date, account, amount, description, and ID filters can narrow the register further.</li>
						<li>Only the creator can delete a Draft. Once submitted, the entry remains part of the accounting/audit history.</li>
					</ul>
				</section>
				<section class="help-topic-panel hidden" data-help-panel="adjustments">
					<h3>Adjusting Entries</h3>
					<p>Adjusting entries record end-of-period changes such as used supplies, insurance expense, depreciation, accrued salaries, rent expense, or earned revenue that was previously unearned.</p>
					<ul>
						<li>Accountants prepare and submit adjusting entries using Chart of Accounts accounts.</li>
						<li>Managers review Pending adjustments and may approve or reject them. A rejection requires a reason.</li>
						<li>Approved adjusting entries post to the ledger and affect the financial statements.</li>
					</ul>
				</section>
				<section class="help-topic-panel hidden" data-help-panel="closing">
					<h3>Closing Entries</h3>
					<p>Closing entries clear temporary account balances at the end of a period. Create and submit them as journal entries; approval posts them to the ledger.</p>
					<ul>
						<li>Choose Closing journal entry in the journal header before saving the draft, then enter the closing date.</li>
						<li>After saving, select an account to see the suggested debit or credit based on its posted balance as of the saved date. Enter and review the lines yourself; suggestions do not fill them in.</li>
						<li>Balance the entry, attach a source document, and submit it. A different Manager must review and approve it.</li>
						<li>Approval checks the temporary account balances again. If they have changed, the Manager can reject the entry so its creator can correct and resubmit it.</li>
					</ul>
				</section>
				<section class="help-topic-panel hidden" data-help-panel="ledger">
					<h3>General Ledger</h3>
					<p>The General Ledger shows posted activity. The same account can appear many times because each row is a separate posting from a journal entry.</p>
					<ul>
						<li>Click an account number or name to open the individual account ledger.</li>
						<li>Click a journal reference such as JE-0008 to open the journal entry that created the posting.</li>
						<li>Debit Total and Credit Total summarize the displayed postings. For a single account, those two totals do not need to be equal. The Running Balance shows that account's balance after each posting.</li>
						<li>Use account, date, and search filters to focus the report before exporting or printing.</li>
					</ul>
				</section>
				<section class="help-topic-panel hidden" data-help-panel="reports">
					<h3>Financial Reports</h3>
					<p>Managers can generate the Trial Balance, Post-Closing Trial Balance, Income Statement, Balance Sheet, and Retained Earnings Statement from approved posted activity.</p>
					<ul>
						<li>Trial Balance compares debit and credit balances as of a selected date. Blank debit/credit cells represent zero values.</li>
						<li>Post-Closing Trial Balance shows balances after closing. It is available when revenue, expense, and distribution accounts have zero balances as of the selected date. If nothing needs closing, no closing entry is required.</li>
						<li>Income Statement shows Revenue, Expenses, and Net Income for a date range.</li>
						<li>Balance Sheet shows Assets, Liabilities, and Equity as of a selected date.</li>
						<li>Retained Earnings shows how beginning retained earnings changes through net income and dividends to reach ending retained earnings.</li>
						<li>View PDF opens the generated document in the browser. Download PDF/HTML saves a copy, and Print prints the on-screen report.</li>
					</ul>
				</section>
				<section class="help-topic-panel hidden" data-help-panel="events">
					<h3>Event Logs</h3>
					<p>Event Logs provide the audit trail for account changes, journal activity, and ledger postings.</p>
					<ul>
						<li>CREATE is the initial creation of a journal draft. Changes to lines or other journal data appear as UPDATE.</li>
						<li>SUBMIT, APPROVE, and REJECT identify status changes when those transitions are available in the stored audit data.</li>
						<li>Open Before and After to compare changed values. Changed fields use stronger visual highlighting while unchanged fields are subdued.</li>
						<li>Use source, action, date, user, and text filters to locate a specific event.</li>
					</ul>
				</section>
				<section class="help-topic-panel hidden" data-help-panel="documents">
					<h3>Source Documents</h3>
					<p>Journal and adjusting entries require at least one supporting source document before submission and approval, such as PDF, Word, Excel, CSV, JPG/JPEG, and PNG files.</p>
					<ul>
						<li>PDF and image documents can be previewed in the browser when storage access is available.</li>
						<li>Other supported files can be downloaded when an in-browser preview is not supported.</li>
						<li>If upload or preview reports that storage is unavailable, the backend's Supabase Storage configuration should be checked.</li>
					</ul>
				</section>
				<section class="help-topic-panel hidden" data-help-panel="statuses">
					<h3>Entry Statuses</h3>
					<dl class="help-status-list">
						<div><dt>Draft</dt><dd>Work in progress. The creator can edit it and, when allowed, delete it.</dd></div>
						<div><dt>Pending</dt><dd>Submitted for manager review. It is no longer a deletable draft.</dd></div>
						<div><dt>Approved</dt><dd>Accepted by the manager. Approved entries are posted and reflected in the ledger and applicable reports.</dd></div>
						<div><dt>Rejected</dt><dd>Returned with a rejection reason. The creator can correct and resubmit it when the workflow allows.</dd></div>
					</dl>
				</section>
				<section class="help-topic-panel hidden" data-help-panel="admin">
					<h3>Admin Tools</h3>
					<p>Admin Tools are shown in the lower-left navigation for every role so the available system area is visible, but the controls are enabled only for Administrators.</p>
					<ul>
						<li>User Management creates and maintains system users and roles.</li>
						<li>Pending Requests reviews first-time access requests.</li>
						<li>Email Users provides the administrative email workflow.</li>
					</ul>
					${user?.role === "ADMIN" ? "<p><strong>Your current Administrator account can use these tools.</strong></p>" : '<p class="muted"><strong>Your current role cannot open Admin Tools.</strong></p>'}
				</section>
			</div>
		`;
		document.body.append(helpDialog);
		helpDialog.querySelector("[data-help-close]")?.addEventListener("click", () => helpDialog.close());
		helpDialog.querySelector(".help-category-list")?.addEventListener("click", event => {
			const button = event.target.closest("[data-help-topic]");
			if (!button) return;
			const topic = button.dataset.helpTopic;
			helpDialog.querySelectorAll("[data-help-topic]").forEach(item => item.classList.toggle("active", item === button));
			helpDialog.querySelectorAll("[data-help-panel]").forEach(panel => panel.classList.toggle("hidden", panel.dataset.helpPanel !== topic));
		});
		helpDialog.addEventListener("click", event => {
			if (event.target === helpDialog) helpDialog.close();
		});
	}
	const sidebarBottom = document.querySelector(".sidebar-bottom.nav");
	if (sidebarBottom) {
		const signOut = sidebarBottom.querySelector("[data-logout]");
		if (!sidebarBottom.querySelector("[data-admin-tools]")) {
			if (user?.role === "ADMIN") {
				const adminTools = document.createElement("details");
				adminTools.className = "sidebar-admin-tools";
				adminTools.setAttribute("data-admin-tools", "");
				adminTools.innerHTML = `
					<summary>${navLabel("admin", "Admin Tools")}</summary>
					<div class="sidebar-admin-links">
						<a href="users.html" data-page="users">${navLabel("users", "User Management")}</a>
						<a href="pending-requests.html" data-page="requests">${navLabel("requests", "Pending Requests")}</a>
						<a href="email-user.html" data-page="email">${navLabel("email", "Email Users")}</a>
					</div>`;
				if (signOut) signOut.insertAdjacentElement("beforebegin", adminTools);
				else sidebarBottom.append(adminTools);
			}
			else {
				const adminTools = document.createElement("button");
				adminTools.type = "button";
				adminTools.className = "sidebar-admin-disabled";
				adminTools.setAttribute("data-admin-tools", "");
				adminTools.disabled = true;
				adminTools.title = "Administrator permission required";
				adminTools.innerHTML = navLabel("admin", "Admin Tools");
				if (signOut) signOut.insertAdjacentElement("beforebegin", adminTools);
				else sidebarBottom.append(adminTools);
			}
		}
		if (!sidebarBottom.querySelector("[data-help-open]")) {
			const helpLink = document.createElement("a");
			helpLink.href = "javascript:void(0)";
			helpLink.setAttribute("data-help-open", "");
			helpLink.innerHTML = navLabel("help", "Help");
			helpLink.title = "Open Big Buckz help";
			helpLink.addEventListener("click", () => document.querySelector(".help-dialog")?.showModal());
			if (signOut) signOut.insertAdjacentElement("beforebegin", helpLink);
			else sidebarBottom.append(helpLink);
		}
		if (!sidebarBottom.querySelector("[data-license-link]")) {
			const licenseLink = document.createElement("a");
			licenseLink.href = "third-party-licenses.html";
			licenseLink.setAttribute("data-license-link", "");
			licenseLink.innerHTML = navLabel("help", "Third-Party Licenses");
			if (signOut) signOut.insertAdjacentElement("beforebegin", licenseLink);
			else sidebarBottom.append(licenseLink);
		}
		if (signOut) {
			signOut.innerHTML = navLabel("signout", "Sign Out");
			signOut.title = "Sign out of Big Buckz";
		}
	}
	// Built-in browser tooltips for buttons/controls without one already.
	document.querySelectorAll("button, a.btn").forEach(control => {
		if (!control.title) {
			const label = control.textContent.trim().replace(/\s+/g, " ");
			if (label)
				control.title = label;
		}
	});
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
				}
				catch (error) {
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
		if (nameEl)
			nameEl.textContent = fullName;
		if (roleEl)
			roleEl.textContent = roleLabel(user.role);
		if (avatarEl) {
			if (user.profileImageUrl) {
				avatarEl.textContent = "";
				avatarEl.style.backgroundImage = `url("${user.profileImageUrl}")`;
				avatarEl.style.backgroundSize = "cover";
				avatarEl.style.backgroundPosition = "center";
			}
			else {
				avatarEl.textContent = `${user.firstName?.[0] || ""}${user.lastName?.[0] || ""}`.toUpperCase() || "U";
			}
		}
	}
	document.querySelectorAll(".nav a[data-page]").forEach(link => {
		if (link.dataset.page === activePage || (activePage === "journals" && link.dataset.page === "journals"))
			link.classList.add("active");
	});
	const activeAdminLink = document.querySelector(".sidebar-admin-tools a.active");
	if (activeAdminLink) activeAdminLink.closest("details").open = true;
	document.querySelectorAll("[data-logout]").forEach(btn => {
		btn.addEventListener("click", async () => {
			try {
				await api.logout();
			}
			catch (error) {
				console.warn("Backend logout failed; clearing local session anyway.", error);
			}
			finally {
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
