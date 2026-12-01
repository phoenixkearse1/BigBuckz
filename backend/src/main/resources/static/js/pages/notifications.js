import { requireSession } from "../auth.js";
import { initializeLayout } from "../layout.js";
import { getFinancialDashboard } from "../dashboard-api.js";
requireSession(); initializeLayout("notifications");
const list=document.querySelector("#notificationList"), status=document.querySelector("#notificationStatus"), refresh=document.querySelector("#refreshNotifications");
async function load(){
 refresh.disabled=true; status.textContent="Loading notifications…"; list.replaceChildren();
 try {
 const data=await getFinancialDashboard();
 if(!Array.isArray(data.messages)) throw new Error("Invalid notification response.");
 status.textContent=data.messages.length?"Current notifications":"No important messages at this time.";
 for(const m of data.messages){
 const item=document.createElement("div"); item.className="card mt-2";
 const p=document.createElement("p"); p.textContent=m.message||m.message_code; item.append(p);
 const link=document.createElement("a"); link.className="btn btn-secondary";
 link.href=m.message_code==="PENDING_USER_REQUESTS"?"pending-requests.html":m.message_code==="PENDING_ADJUSTMENTS"?"adjusting-entries.html":"journals.html";
 link.textContent="View related records"; item.append(link); list.append(item);
 }
 }catch(e){status.textContent=e.message||"Unable to load notifications.";}finally{refresh.disabled=false;}
}
refresh.addEventListener("click",load);load();
