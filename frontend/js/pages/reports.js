import { getSession, requireSession } from "../auth.js";
import { initializeLayout } from "../layout.js";
requireSession(); initializeLayout("reports");
const role=getSession()?.role;
for (const [id,allowed] of [["adminReports",role==="ADMIN"],["financialReports",role==="MANAGER"]]) {
 const section=document.getElementById(id);
 if (allowed) section.hidden=false; else section.remove();
}
