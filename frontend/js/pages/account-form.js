import { api } from "../api.js";
import { getSession, requireSession } from "../auth.js";
import { initializeLayout } from "../layout.js";
import { setAlert } from "../validation.js";
requireSession(); initializeLayout("accounts");
const user=getSession(), form=document.querySelector("#accountForm"), alertBox=document.querySelector("#alert"), cat=document.querySelector("#categoryId"), sub=document.querySelector("#subcategoryId"), save=document.querySelector("#saveAccount");
const id=new URLSearchParams(location.search).get("id"), editing=Boolean(id);
if(user?.role!=="ADMIN"){setAlert(alertBox,"Only Administrators can add or edit accounts.");form.querySelectorAll("input,select,textarea,button").forEach(x=>x.disabled=true)}
const itemId=(x,k)=>k==="category"?(x.categoryId??x.id):(x.subcategoryId??x.id);
const itemLabel=(x,k)=>k==="category"?(x.categoryName??x.name??x.category??`Category ${itemId(x,k)}`):(x.subcategoryName??x.name??x.subcategory??`Subcategory ${itemId(x,k)}`);
async function loadCats(selected=""){const rows=await api.getAccountCategories();cat.innerHTML='<option value="">Select category</option>'+rows.map(x=>`<option value="${itemId(x,"category")}" ${String(itemId(x,"category"))===String(selected)?"selected":""}>${itemLabel(x,"category")}</option>`).join("")}
async function loadSubs(categoryId,selected=""){if(!categoryId){sub.innerHTML='<option value="">Select subcategory</option>';return}const rows=await api.getAccountSubcategories(categoryId);sub.innerHTML='<option value="">Select subcategory</option>'+rows.map(x=>`<option value="${itemId(x,"subcategory")}" ${String(itemId(x,"subcategory"))===String(selected)?"selected":""}>${itemLabel(x,"subcategory")}</option>`).join("")}
cat.addEventListener("change",()=>loadSubs(cat.value));
const nullable=v=>String(v??"").trim()||null, num=v=>Number.isFinite(Number(v))?Number(v):0;
function payload(){return{accountName:form.accountName.value.trim(),accountNumber:Number(form.accountNumber.value),accountDescription:nullable(form.accountDescription.value),normalSide:nullable(form.normalSide.value),categoryId:Number(form.categoryId.value),subcategoryId:Number(form.subcategoryId.value),initialBalance:num(form.initialBalance.value),debit:num(form.debit.value),credit:num(form.credit.value),balance:num(form.balance.value),displayOrder:Number(form.displayOrder.value),statement:nullable(form.statement.value),comment:nullable(form.comment.value)}}
function fill(a){for(const k of ["accountName","accountNumber","accountDescription","normalSide","initialBalance","debit","credit","balance","displayOrder","statement","comment"])if(form[k])form[k].value=a[k]??""}
form.addEventListener("submit",async e=>{e.preventDefault();if(user?.role!=="ADMIN"||!form.reportValidity())return;save.disabled=true;save.textContent="Saving...";try{const result=editing?await api.updateAccount(id,payload()):await api.createAccount(payload());location.href=`account-details.html?id=${result?.accountId??id}` }catch(err){setAlert(alertBox,err.message||"Unable to save account.")}finally{save.disabled=false;save.textContent="Save Account"}});
(async()=>{try{if(editing){document.querySelector("#formHeading").textContent="Edit Account";const a=await api.getAccount(id);await loadCats(a.categoryId);await loadSubs(a.categoryId,a.subcategoryId);fill(a)}else await loadCats()}catch(e){setAlert(alertBox,e.message||"Unable to load account form.")}})();
