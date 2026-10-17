import { api } from "../api.js";
import { getSession, requireSession } from "../auth.js";
import { initializeLayout } from "../layout.js";
import { setAlert } from "../validation.js";
requireSession(); initializeLayout("accounts");
const user=getSession(), alertBox=document.querySelector("#alert"), tbody=document.querySelector("#accountsBody");
const q=document.querySelector("#accountSearch"), category=document.querySelector("#categoryFilter"), subcategory=document.querySelector("#subcategoryFilter"), active=document.querySelector("#activeFilter"), min=document.querySelector("#minBalanceFilter"), max=document.querySelector("#maxBalanceFilter");
const isAdmin=user?.role==="ADMIN";
document.querySelectorAll(".admin-only").forEach(el=>{if(!isAdmin)el.classList.add("hidden")});
const money=v=>Number(v??0).toLocaleString("en-US",{minimumFractionDigits:2,maximumFractionDigits:2});
const label=(x,k)=>k==="category"?(x.categoryName??x.name??x.category??""):(x.subcategoryName??x.name??x.subcategory??"");
async function initFilters(){const [cats,subs]=await Promise.all([api.getAccountCategories(),api.getAccountSubcategories()]);category.innerHTML='<option value="">Category: All</option>'+cats.map(x=>`<option value="${label(x,"category")}">${label(x,"category")}</option>`).join("");subcategory.innerHTML='<option value="">Subcategory: All</option>'+subs.map(x=>`<option value="${label(x,"subcategory")}">${label(x,"subcategory")}</option>`).join("")}
async function load(){try{const rows=await api.getAccounts({q:q.value.trim(),category:category.value,subcategory:subcategory.value,active:active.value,minBalance:min.value,maxBalance:max.value});tbody.innerHTML=rows.map(a=>`<tr class="account-row" data-id="${a.accountId}"><td>${a.accountNumber??"—"}</td><td><strong>${a.accountName??"—"}</strong><div class="small muted">${a.accountDescription??""}</div></td><td>${a.category??"—"}</td><td>${a.subcategory??"—"}</td><td>${a.normalSide??"—"}</td><td>$${money(a.balance)}</td><td><span class="badge ${a.active?"badge-active":"badge-inactive"}">${a.active?"ACTIVE":"INACTIVE"}</span></td>${isAdmin?`<td><div class="actions"><a class="btn btn-edit btn-sm" href="account-form.html?id=${a.accountId}">Edit</a><a class="btn btn-secondary btn-sm" href="account-details.html?id=${a.accountId}">Details</a></div></td>`:""}</tr>`).join("");if(!rows.length)tbody.innerHTML=`<tr><td colspan="${isAdmin?8:7}"><div class="empty-state">No accounts match the selected filters.</div></td></tr>`}catch(e){setAlert(alertBox,e.message||"Unable to load accounts.")}}
let timer;q.addEventListener("input",()=>{clearTimeout(timer);timer=setTimeout(load,250)});[category,subcategory,active,min,max].forEach(el=>el.addEventListener("change",load));
document.querySelector("#clearFilters").addEventListener("click",()=>{[q,min,max].forEach(x=>x.value="");[category,subcategory,active].forEach(x=>x.value="");load()});
tbody.addEventListener("click",e=>{if(e.target.closest("a,button"))return;const row=e.target.closest(".account-row");if(row)location.href=`account-details.html?id=${row.dataset.id}`});
(async()=>{try{await initFilters();await load()}catch(e){setAlert(alertBox,e.message||"Unable to initialize Chart of Accounts.")}})();
