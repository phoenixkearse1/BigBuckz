import test from "node:test";
import assert from "node:assert/strict";
import {formatRatio,formatMoney,statusInfo,periodQuery,dashboardRatioGroups,previousRatioPeriods,ratioTrendPoints} from "../../frontend/js/dashboard-utils.js";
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

test("featured ratios are ordered and non-featured warnings remain visible",()=>{
 const ratios=[{ratio_code:"QUICK_RATIO",value:2,status:"GREEN"},{ratio_code:"DEBT_EQUITY",value:2,status:"RED"},{ratio_code:"ROA",value:.1,status:"YELLOW"},{ratio_code:"CURRENT_RATIO",value:2,status:"GREEN"},{ratio_code:"EPS",value:null,status:"NOT_AVAILABLE"}];
 const result=dashboardRatioGroups(ratios);
 assert.deepEqual(result.featured.map(r=>r.ratio_code),["CURRENT_RATIO","ROA","QUICK_RATIO"]);
 assert.deepEqual(result.attention.map(r=>r.ratio_code),["DEBT_EQUITY"]);
 assert.equal(result.available.length,4); assert.equal(result.unavailable.length,1);
});

test("trend periods are chronological, adjacent and equal in length across a leap day", () => {
    assert.deepEqual(previousRatioPeriods("2024-03-01", "2024-03-02"), [
        {from:"2024-02-24", to:"2024-02-25"},
        {from:"2024-02-26", to:"2024-02-27"},
        {from:"2024-02-28", to:"2024-02-29"}
    ]);
    assert.deepEqual(previousRatioPeriods("0001-01-01", "0001-01-01"), []);
    assert.deepEqual(previousRatioPeriods(undefined, undefined), []);
});

test("trend points preserve zero, negative values and gaps in ratio history", () => {
    const ratio = {ratio_code:"ROA", unit:"PERCENT"};
    assert.deepEqual(ratioTrendPoints(ratio, [
        {ratios:[{ratio_code:"ROA", value:"0"}]},
        {},
        {ratios:[{ratio_code:"ROA", value:null}, {ratio_code:"ROE", value:3}]},
        {ratios:[{ratio_code:"ROA", value:"-0.05"}]}
    ]), [0, null, null, -0.05]);
});
