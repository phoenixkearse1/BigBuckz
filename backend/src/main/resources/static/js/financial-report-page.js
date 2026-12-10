import { getSession, requireSession } from "./auth.js";
import { initializeLayout } from "./layout.js";
import { financialReportApi } from "./financial-report-api.js";
import { clearError, filename, saveBlob, showError, todayLocal, validateRange } from "./financial-report-utils.js";

export function initializeFinancialReportPage(activePage = "reports") {
	requireSession();
	initializeLayout(activePage);
	const user = getSession();
	const errorBox = document.querySelector("#reportError");
	const successBox = document.querySelector("#reportSuccess");
	const emptyBox = document.querySelector("#reportEmpty");
	const contentBox = document.querySelector("#reportContent");
	const heading = document.createElement("header");
	heading.className = "financial-report-title";
	const brand = document.createElement("div");
	brand.textContent = "BigBuckz";
	const title = document.createElement("h2");
	const period = document.createElement("p");
	heading.append(brand, title, period);
	contentBox.prepend(heading);

	function setReportHeading(dates, reportTitle = document.querySelector(".page-heading h1").textContent) {
		title.textContent = reportTitle;
		period.textContent = dates.asOf
			? `As of ${dates.asOf}`
			: `For the period ${dates.from} through ${dates.to}`;
	}

	function ensureManager() {
		if (user?.role !== "MANAGER") throw new Error("Financial reports are available to Managers only.");
	}

	function success(message) {
		successBox.textContent = message;
		successBox.classList.remove("hidden");
		clearError(errorBox);
	}

	function setContentVisible(visible, emptyMessage = "No report data was returned.") {
		emptyBox.textContent = emptyMessage;
		emptyBox.classList.toggle("hidden", visible);
		contentBox.classList.toggle("hidden", !visible);
	}

	async function busy(button, work) {
		const original = button.textContent;
		button.disabled = true;
		button.textContent = "Working…";
		try { return await work(); }
		finally { button.disabled = false; button.textContent = original; }
	}

	function bindActions(report, getDates) {
		const selectedReport = () => typeof report === "function" ? report() : report;
		// Open the preview tab synchronously to avoid popup blockers; reuse the
		// server-generated PDF to keep previews and downloads identical.
		const previewButton = document.querySelector("#previewPdf");
		previewButton?.addEventListener("click", async event => {
			let tab = null;
			try {
				ensureManager();
				const dates = getDates();
				tab = window.open("about:blank", "_blank");
				if (!tab) throw new Error("Your browser blocked the preview. Allow pop-ups for BigBuckz.");
				tab.document.title = "Loading financial report...";
				await busy(event.currentTarget, async () => {
					const result = await financialReportApi.downloadReport(selectedReport(), dates, "pdf");
					const blobUrl = URL.createObjectURL(new Blob([result.blob], { type: "application/pdf" }));
					tab.location.replace(blobUrl);
					// The new tab holds its own resource until closed. Delay revocation for
					// browsers that asynchronously load PDF documents.
					setTimeout(() => URL.revokeObjectURL(blobUrl), 120000);
				});
			} catch (error) {
				if (tab && !tab.closed) tab.close();
				showError(errorBox, error);
			}
		});
		for (const [selector, format] of [["#downloadPdf", "pdf"], ["#downloadHtml", "html"]]) {
			document.querySelector(selector).addEventListener("click", async event => {
				try {
					ensureManager();
					const dates = getDates();
					await busy(event.currentTarget, async () => {
						const reportName = selectedReport();
						const result = await financialReportApi.downloadReport(reportName, dates, format);
						saveBlob(result.blob, filename(reportName, dates, format));
					});
				}
				catch (error) { showError(errorBox, error); }
			});
		}

		document.querySelector("#emailReport").addEventListener("click", async event => {
			try {
				ensureManager();
				const dates = getDates();
				const entered = window.prompt("Recipient email. Leave blank to send to your Manager account email.", "");
				if (entered === null) return;
				const recipient = entered.trim() || null;
				await busy(event.currentTarget, () => financialReportApi.emailReport(selectedReport(), dates, recipient));
				success(recipient ? `Report sent to ${recipient}.` : "Report sent to your Manager account email.");
			}
			catch (error) { showError(errorBox, error); }
		});

		document.querySelector("#printReport").addEventListener("click", () => window.print());
	}

	if (user?.role !== "MANAGER") {
		showError(errorBox, new Error("Financial reports are available to Managers only."));
		document.querySelectorAll("button").forEach(button => button.disabled = true);
	}

	return { user, errorBox, successBox, emptyBox, contentBox, ensureManager, success, setContentVisible, setReportHeading, bindActions, todayLocal, validateRange };
}
