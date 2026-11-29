import test from "node:test";
import assert from "node:assert/strict";
import {formatRatio,formatMoney,statusInfo,periodQuery} from "../../frontend/js/dashboard-utils.js";
test("formats decimal ratio percentages, multiples and true zeros",()=>{
 assert.equal(formatRatio(.33705773,"PERCENT"),"33.71%");
 assert.equal(formatRatio(8.90841584,"MULTIPLE"),"8.91x");
 assert.equal(formatRatio(0,"PERCENT"),"0.00%");
 assert.equal(formatMoney(4525),"$4,525.00");
});
test("unavailable is not zero",()=>{
 assert.equal(formatRatio(null,"PERCENT"),"N/A");
 assert.equal(formatMoney(null),"N/A");
});
test("three health statuses and neutral unavailable",()=>{
 for(const code of ["GREEN","YELLOW","RED"]) assert.equal(statusInfo(code).className,code.toLowerCase());
 assert.equal(statusInfo("NOT_AVAILABLE").className,"neutral");
 assert.equal(statusInfo("UNRATED").className,"neutral");
});
test("default and explicit date filters",()=>{
 assert.equal(periodQuery(),"");
 assert.equal(periodQuery("2010-04-01","2010-04-30"),"?from=2010-04-01&to=2010-04-30");
 assert.throws(()=>periodQuery("2010-04-01"));
 assert.throws(()=>periodQuery("2010-04-30","2010-04-01"));
});
