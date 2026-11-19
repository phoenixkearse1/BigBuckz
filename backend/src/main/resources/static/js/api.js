import { mockUsers, mockRequests, mockSecurityQuestions } from "./mock-data.js";
// Real Spring Boot API mode for Sprint 1 integration testing.
export const USE_MOCK_API = false;
const isLocalhost = window.location.hostname === "localhost" ||
	window.location.hostname === "127.0.0.1";
// Local development keeps using localhost. Hosted builds use the Render API
// service URL. If the Render service gets a different name, update this URL.
// Optional staging override, injected before modules load by the browser acceptance runner.
// Default deployed behavior is unchanged; do not add secrets or credentials here.
const configuredApiUrl = typeof window.__BIGBUCKZ_API_BASE_URL === "string"
  && /^https?:\/\//.test(window.__BIGBUCKZ_API_BASE_URL)
  ? window.__BIGBUCKZ_API_BASE_URL.replace(/\/$/, "") : null;
// When frontend assets are packaged into the backend's own static resources,
// use the current origin for all requests. This keeps JSESSIONID and the CSRF
// token first-party in Safari; credentials: include does NOT override Safari's
// third-party cookie restrictions when hosted on a separate Render site.
const isSameOriginBackend = window.location.hostname === "bigbuckz.onrender.com";
export const API_BASE_URL = configuredApiUrl || (isSameOriginBackend
  ? window.location.origin
  : isLocalhost ? "http://localhost:8080" : "https://bigbuckz.onrender.com");
const delay = (ms = 250) => new Promise(resolve => setTimeout(resolve, ms));
function jsonHeaders() {
	return { "Content-Type": "application/json" };
}
export async function request(path, options = {}) {
	const headers = { ...jsonHeaders(), ...(options.headers || {}) };
	const method = (options.method || "GET").toUpperCase();
	const pathname = new URL(path, API_BASE_URL).pathname;
	const accountPath = pathname === "/api/accounts" || pathname.startsWith("/api/accounts/");
	if (accountPath && !["GET", "HEAD", "OPTIONS", "TRACE"].includes(method)) {
		// Fresh credentialed bootstrap handles token rotation and separate frontend/API origins.
		// Do not cache tokens or automatically replay a failed write.
		const csrf = await request("/api/auth/csrf", { cache: "no-store" });
		if (!csrf || typeof csrf.token !== "string" || !csrf.token ||
			typeof csrf.headerName !== "string" || !csrf.headerName) {
			throw new Error("Unable to prepare the account request. Please try again.");
		}
		headers[csrf.headerName] = csrf.token;
	}
	const response = await fetch(`${API_BASE_URL}${path}`, {
		...options,
		credentials: "include",
		headers
	});
	if (!response.ok) {
		let message = "Request failed.";
		try {
			const body = await response.json();
			message = body.message || body.error || message;
		}
		catch { }
		throw new Error(message);
	}
	if (response.status === 204)
		return null;
	const contentType = response.headers.get("content-type") || "";
	if (!contentType.includes("application/json")) {
		return response.text();
	}
	return response.json();
}
function nextId(items) {
	return Math.max(0, ...items.map(item => Number(item.id))) + 1;
}
function loadUsers() {
	const saved = localStorage.getItem("bb_mock_users");
	if (saved)
		return JSON.parse(saved);
	localStorage.setItem("bb_mock_users", JSON.stringify(mockUsers));
	return structuredClone(mockUsers);
}
function saveUsers(users) {
	localStorage.setItem("bb_mock_users", JSON.stringify(users));
}
function loadRequests() {
	const saved = localStorage.getItem("bb_mock_requests");
	if (saved)
		return JSON.parse(saved);
	localStorage.setItem("bb_mock_requests", JSON.stringify(mockRequests));
	return structuredClone(mockRequests);
}
function saveRequests(items) {
	localStorage.setItem("bb_mock_requests", JSON.stringify(items));
}
export const api = {
	async uploadProfilePicture(file) {
		const formData = new FormData();
		formData.append("file", file);
		const response = await fetch(`${API_BASE_URL}/api/profile/image`, {
			method: "POST",
			credentials: "include",
			body: formData
		});
		if (!response.ok) {
			throw new Error("Profile picture upload failed.");
		}
		return response.json();
	},
	async login(username, password) {
		if (!USE_MOCK_API) {
			return request("/api/auth/login", {
				method: "POST",
				body: JSON.stringify({ username, password })
			});
		}
		await delay();
		if (username.toLowerCase() === "locked") {
			throw new Error("This account is suspended.");
		}
		if (!username || !password) {
			throw new Error("Username and password are required.");
		}
		const users = loadUsers();
		const user = users.find(u => u.username.toLowerCase() === username.toLowerCase()) || users[0];
		if (user.accountStatus === "SUSPENDED") {
			throw new Error("This account is suspended.");
		}
		if (user.accountStatus === "INACTIVE") {
			throw new Error("This account is inactive.");
		}
		return {
			userId: user.id,
			username: user.username,
			firstName: user.firstName,
			lastName: user.lastName,
			role: user.role,
			profileImageUrl: user.profileImageUrl,
			accountStatus: user.accountStatus
		};
	},
	async logout() {
		if (!USE_MOCK_API) {
			return request("/api/auth/logout", { method: "POST" });
		}
		await delay(100);
		return { message: "Logged out successfully." };
	},
	async requestAccount(data) {
		if (!USE_MOCK_API) {
			return request("/api/user-requests", {
				method: "POST",
				body: JSON.stringify(data)
			});
		}
		await delay();
		const requests = loadRequests();
		requests.push({
			id: nextId(requests),
			...data,
			requestStatus: "PENDING",
			createdAt: new Date().toISOString().slice(0, 10)
		});
		saveRequests(requests);
		return { success: true };
	},
	async forgotPassword(email, userId) {
		if (!USE_MOCK_API) {
			const securityQuestions = await request("/api/auth/forgot-password", {
				method: "POST",
				body: JSON.stringify({ email, userId: Number(userId) })
			});
			return {
				userId: Number(userId),
				securityQuestions
			};
		}
		await delay();
		return {
			userId: Number(userId) || 1,
			securityQuestions: mockSecurityQuestions
		};
	},
	async verifySecurityAnswers(userId, answers) {
		if (!USE_MOCK_API) {
			return request("/api/auth/verify-security-answers", {
				method: "POST",
				body: JSON.stringify({ userId: Number(userId), answers })
			});
		}
		await delay();
		return {
			message: "Security answers verified.",
			resetToken: "mock-reset-token"
		};
	},
	async resetPassword(userId, resetToken, newPassword) {
		if (!USE_MOCK_API) {
			return request("/api/auth/reset-password", {
				method: "POST",
				body: JSON.stringify({ userId: Number(userId), resetToken, newPassword })
			});
		}
		await delay();
		return { message: "Password reset successfully." };
	},
	async getUsers() {
		if (!USE_MOCK_API)
			return request("/api/admin/users");
		await delay(100);
		return loadUsers();
	},
	async getSecurityQuestions() {
		if (!USE_MOCK_API)
			return request("/api/admin/users/security-questions");
		await delay(100);
		return mockSecurityQuestions;
	},
	async createUser(data) {
		if (!USE_MOCK_API) {
			return request("/api/admin/users", {
				method: "POST",
				body: JSON.stringify(data)
			});
		}
		await delay();
		const users = loadUsers();
		const createdAt = new Date().toISOString().slice(0, 10);
		const dt = new Date();
		const mm = String(dt.getMonth() + 1).padStart(2, "0");
		const yy = String(dt.getFullYear()).slice(-2);
		const username = `${data.firstName[0]}${data.lastName}${mm}${yy}`.toLowerCase().replace(/[^a-z0-9]/g, "");
		const newUser = {
			id: nextId(users),
			username,
			profileImageUrl: "",
			failedLoginAttempts: 0,
			passwordExpiresAt: null,
			suspensionStart: null,
			suspensionEnd: null,
			accountStatus: "ACTIVE",
			createdAt,
			...data
		};
		users.push(newUser);
		saveUsers(users);
		return newUser;
	},
	async updateUser(id, data) {
		if (!USE_MOCK_API) {
			return request(`/api/admin/users/${id}`, {
				method: "PUT",
				body: JSON.stringify(data)
			});
		}
		await delay();
		const users = loadUsers();
		const index = users.findIndex(u => String(u.id) === String(id));
		if (index === -1)
			throw new Error("User not found.");
		users[index] = { ...users[index], ...data };
		saveUsers(users);
		return users[index];
	},
	async activateUser(id) {
		if (!USE_MOCK_API) {
			return request(`/api/admin/users/${id}/activate`, { method: "PUT" });
		}
		return this.updateUser(id, { accountStatus: "ACTIVE", suspensionStart: null, suspensionEnd: null });
	},
	async deactivateUser(id) {
		if (!USE_MOCK_API) {
			return request(`/api/admin/users/${id}/deactivate`, { method: "PUT" });
		}
		return this.updateUser(id, { accountStatus: "INACTIVE" });
	},
	async suspendUser(id, suspensionStart, suspensionEnd) {
		if (!USE_MOCK_API) {
			return request(`/api/admin/users/${id}/suspend`, {
				method: "PUT",
				body: JSON.stringify({ suspensionStart, suspensionEnd })
			});
		}
		return this.updateUser(id, {
			accountStatus: "SUSPENDED",
			suspensionStart,
			suspensionEnd
		});
	},
	async getRequests() {
		if (!USE_MOCK_API) {
			return request("/api/admin/user-requests/pending");
		}
		await delay(100);
		return loadRequests();
	},
	async getAllRequestsReport() {
		if (!USE_MOCK_API) {
			return request("/api/admin/user-requests");
		}
		await delay(100);
		return loadRequests();
	},
	async approveRequest(id, roleName = "ACCOUNTANT", password = null, securityAnswers = []) {
		if (!USE_MOCK_API) {
			if (!password) {
				throw new Error("A temporary password is required to approve a user request.");
			}
			return request(`/api/admin/user-requests/${id}/approve`, {
				method: "PUT",
				body: JSON.stringify({ roleName, password, securityAnswers })
			});
		}
		await delay();
		const requests = loadRequests();
		const requestItem = requests.find(r => String(r.id) === String(id));
		if (!requestItem)
			throw new Error("Request not found.");
		requestItem.requestStatus = "APPROVED";
		saveRequests(requests);
		return this.createUser({
			firstName: requestItem.firstName,
			lastName: requestItem.lastName,
			email: requestItem.email,
			address: requestItem.address,
			dateOfBirth: requestItem.dateOfBirth,
			roleName,
			password: password || "MockPass1!"
		});
	},
	async rejectRequest(id) {
		if (!USE_MOCK_API) {
			return request(`/api/admin/user-requests/${id}/reject`, { method: "PUT" });
		}
		await delay();
		const requests = loadRequests();
		const requestItem = requests.find(r => String(r.id) === String(id));
		if (!requestItem)
			throw new Error("Request not found.");
		requestItem.requestStatus = "REJECTED";
		saveRequests(requests);
		return { success: true };
	},
	async getUsersReport() {
		if (!USE_MOCK_API)
			return request("/api/admin/reports/users");
		return this.getUsers();
	},
	async getExpiredPasswordsReport() {
		if (!USE_MOCK_API)
			return request("/api/admin/reports/expired-passwords");
		const users = await this.getUsers();
		const today = new Date().toISOString().slice(0, 10);
		return users.filter(u => u.passwordExpiresAt && u.passwordExpiresAt < today);
	},
	async getPasswordsExpiringSoonReport() {
		if (!USE_MOCK_API)
			return request("/api/admin/reports/passwords-expiring-soon");
		return [];
	},
	async getErrorMessage(code, fallback = "An error occurred.") {
		try {
			const result = await request(`/api/messages/${encodeURIComponent(code)}`);
			return result.message || fallback;
		}
		catch {
			return fallback;
		}
	},
	async sendEmailToUser(id, subject, message) {
		if (!USE_MOCK_API) {
			return request(`/api/admin/users/${id}/email`, {
				method: "POST",
				body: JSON.stringify({ subject, message })
			});
		}
		await delay();
		return { success: true };
	},
	async getAccounts(filters = {}) {
		const params = new URLSearchParams();
		if (filters.q)
			params.set("q", filters.q);
		if (filters.category)
			params.set("category", filters.category);
		if (filters.subcategory)
			params.set("subcategory", filters.subcategory);
		if (filters.active !== undefined && filters.active !== "") {
			params.set("active", filters.active);
		}
		if (filters.minBalance)
			params.set("minBalance", filters.minBalance);
		if (filters.maxBalance)
			params.set("maxBalance", filters.maxBalance);
		const query = params.toString();
		return request(`/api/accounts${query ? `?${query}` : ""}`);
	},
	async getAccount(id) {
		return request(`/api/accounts/${id}`);
	},
	async getAccountCategories() {
		return request("/api/accounts/categories");
	},
	async getAccountSubcategories(categoryId = null) {
		const query = categoryId ? `?categoryId=${categoryId}` : "";
		return request(`/api/accounts/subcategories${query}`);
	},
	async createAccount(data) {
		return request("/api/accounts", {
			method: "POST",
			body: JSON.stringify(data)
		});
	},
	async updateAccount(id, data) {
		return request(`/api/accounts/${id}`, {
			method: "PUT",
			body: JSON.stringify(data)
		});
	},
	async deactivateAccount(id) {
		return request(`/api/accounts/${id}/deactivate`, {
			method: "PUT"
		});
	},
	async reactivateAccount(id) {
		return request(`/api/accounts/${id}/reactivate`, {
			method: "PUT"
		});
	},
	async getAccountEvents(id) {
		return request(`/api/accounts/${id}/events`);
	}
};
