import { getSession, requireSession } from "../auth.js";
import { initializeLayout } from "../layout.js";

requireSession();
initializeLayout("reports");

const user = getSession();
if (user?.role !== "ADMIN") document.querySelector("#adminReports")?.remove();
if (user?.role !== "MANAGER") document.querySelector("#financialReports")?.remove();
