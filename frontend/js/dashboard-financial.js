import { getFinancialDashboard } from "./dashboard-api.js";
import { formatRatio, formatMoney, statusInfo, dashboardRatioGroups, previousRatioPeriods, ratioTrendPoints } from "./dashboard-utils.js";

const CATEGORIES = ["PROFITABILITY","LIQUIDITY","LEVERAGE","ACTIVITY","OTHER"];
const LABELS = {PROFITABILITY:"Profitability", LIQUIDITY:"Liquidity", LEVERAGE:"Leverage", ACTIVITY:"Activity", OTHER:"Other ratios"};
function el(tag, text, cls) {
    const node = document.createElement(tag);
    if (text !== undefined && text !== null) node.textContent = String(text);
    if (cls) node.className = cls;
    return node;
}
function ratioTrend(ratio, periods) {
    const points = ratioTrendPoints(ratio, periods);
    const values = points.filter(value => value !== null);
    const min = Math.min(0, ...values);
    const span = Math.max(0, ...values) - min || 1;
    const chart = el("ul", null, "s5-trend");
    chart.setAttribute("role", "list");
    chart.setAttribute("aria-label", ratio.ratio_name + " by reporting period");

    points.forEach((value, index) => {
        if (value === null) return;
        const {from, to} = periods[index];
        const row = el("li", null, index === points.length - 1 ? "s5-trend-current" : null);
        const date = el("time", to.slice(5).replace("-", "/"));
        date.dateTime = to;
        date.title = from + " to " + to;
        date.setAttribute("aria-label", from + " to " + to);

        const track = el("span", null, "s5-trend-track");
        track.setAttribute("aria-hidden", "true");
        const bar = el("span", null, "s5-trend-bar");
        bar.style.left = (Math.min(0, value) - min) / span * 100 + "%";
        bar.style.width = Math.abs(value) / span * 100 + "%";
        track.append(bar);
        if (min < 0) {
            const axis = el("span", null, "s5-trend-axis");
            axis.style.left = -min / span * 100 + "%";
            track.append(axis);
        }

        row.append(date, track, el("span", formatRatio(value, ratio.unit), "s5-trend-value"));
        chart.append(row);
    });
    return chart;
}
function ratioCard(r, periods) {
    const status = statusInfo(r.status);
    const card = el("article", null, "s5-ratio s5-" + status.className);
    card.append(el("h4",r.ratio_name),el("strong",formatRatio(r.value,r.unit),"s5-value"),el("span",status.label,"s5-status"));
    if (formatRatio(r.value, r.unit) !== "N/A") card.append(ratioTrend(r, periods));
    const details = el("details");
    details.append(el("summary","Formula and interpretation"),el("p",r.formula),el("p",r.description));
    if (r.unavailable_reason) details.append(el("p",r.unavailable_reason));
    if (r.green_boundary != null && r.yellow_boundary != null) {
        const direction = r.threshold_direction === "LOWER" ? "at or below" : "at or above";
        details.append(el("p","Green: "+direction+" "+formatRatio(r.green_boundary,r.unit)+"; yellow cutoff: "+formatRatio(r.yellow_boundary,r.unit)+"."));
    }
    if (r.threshold_period_basis) details.append(el("p","Benchmark period: "+r.threshold_period_basis.replaceAll("_"," ").toLowerCase()));
    if (r.benchmark_source) details.append(el("p",r.benchmark_source));
    if (r.provisional) details.append(el("p","Project-selected screening band; not an established industry benchmark."));
    card.append(details);
    return card;
}
export function mountFinancialDashboard(root) {
    if (!root) return;
    root.innerHTML = '<div class="s5-dashboard-heading"><div><h2>Financial dashboard</h2><p class="muted">Financial ratios based on approved ledger activity.</p></div><button type="button" class="btn btn-secondary" data-collapse aria-expanded="true" aria-controls="s5-dashboard-body" title="Minimize financial dashboard">Minimize ▴</button></div><div id="s5-dashboard-body"><form class="s5-filters"><label>From <input name="from" type="date" required></label><label>To <input name="to" type="date" required></label><button class="btn btn-primary" type="submit" title="Apply reporting dates">Apply</button><button class="btn btn-secondary" type="button" data-reset title="Restore solved problem accounting period">Reset</button></form><p class="s5-feedback" role="status" aria-live="polite"></p><div data-results></div></div>';
    const toggle = root.querySelector("[data-collapse]");
    const body = root.querySelector("#s5-dashboard-body");
    toggle.addEventListener("click", () => {
        body.hidden = !body.hidden;
        toggle.setAttribute("aria-expanded", String(!body.hidden));
        toggle.textContent = body.hidden ? "Expand ▾" : "Minimize ▴";
        toggle.title = body.hidden ? "Expand financial dashboard" : "Minimize financial dashboard";
    });
    const form = root.querySelector("form"), from = form.elements.from, to = form.elements.to;
    const feedback = root.querySelector(".s5-feedback"), results = root.querySelector("[data-results]");
    let active;
    function render(data, periods) {
        if (!data || !data.metrics || !Array.isArray(data.ratios) || !Array.isArray(data.messages)) throw new Error("Unexpected financial dashboard response.");
        from.value = data.report_from || ""; to.value = data.report_to || "";
        const m = data.metrics;
        const groups = dashboardRatioGroups(data.ratios);
        const overview = el("div",null,"s5-grid s5-overview");
        for (const [key,label] of Object.entries({revenue:"Revenue",expenses:"Expenses",net_income:"Net income",assets:"Assets",liabilities:"Liabilities",equity:"Equity"})) {
            const item = el("div",null,"s5-metric"); item.append(el("span",label),el("strong",formatMoney(m[key]))); overview.append(item);
        }
        results.append(el("h3","Financial overview"),overview);
        if (!m.has_posted_data) results.append(el("p","No approved posted data for this reporting date.","s5-note"));
        else if (!m.has_period_activity) results.append(el("p","No posted income or expense activity in this period.","s5-note"));
        if (m.is_balanced === false) results.append(el("p","Accounting balances do not reconcile. Review the financial reports.","s5-note"));
        results.append(el("h3","Key financial ratios","s5-feature-heading"));
        const featured = el("div",null,"s5-grid s5-featured");
        for (const r of groups.featured) featured.append(ratioCard(r, periods));
        results.append(el("p","Bars compare available periods of the same length. Labels show period end dates.","s5-note"));
        if (periods.some(period => !period.ratios)) {
            results.append(el("p","Some earlier periods could not be loaded.","s5-note"));
        }
        results.append(featured);
        const legend = el("div",null,"s5-legend");
        for (const code of ["GREEN","YELLOW","RED","NOT_AVAILABLE"]) {
            const info = statusInfo(code); legend.append(el("span",info.label,"s5-status s5-"+info.className));
        }
        results.append(legend);
        if (data.ratios.some(r=>r.provisional)) results.append(el("p","Color ranges are classroom screening guidelines, informed by research where comparable benchmarks exist. They vary by industry and reporting period.","s5-note"));
        if (groups.attention.length) {
            const alerts = el("section",null,"s5-messages");
            alerts.append(el("h3","Additional ratios needing attention"));
            for (const r of groups.attention) {
                const info = statusInfo(r.status);
                alerts.append(el("p",r.ratio_name+" — "+formatRatio(r.value,r.unit)+" — "+info.label,"s5-status s5-"+info.className));
            }
            results.append(alerts);
        }
        const messages = el("section",null,"s5-messages");
        messages.append(el("h3","Important messages"));
        if (!data.messages.length) messages.append(el("p","No important messages at this time.","muted"));
        else for (const msg of data.messages) messages.append(el("p",msg.message || msg.message_code));
        results.append(messages);
        const all = el("details",null,"s5-all-ratios");
        all.append(el("summary","View all financial ratios ("+groups.available.length+" calculated · "+groups.unavailable.length+" unavailable)"));
        for (const category of [...new Set([...CATEGORIES,...data.ratios.map(r=>r.category)])]) {
            const rows = groups.available.filter(r=>r.category===category);
            if (!rows.length) continue;
            const group = el("section",null,"s5-group"), grid = el("div",null,"s5-grid s5-detail-grid");
            group.append(el("h3",LABELS[category] || category));
            for (const r of rows) grid.append(ratioCard(r, periods));
            group.append(grid); all.append(group);
        }
        if (!data.ratios.length) all.append(el("p","No financial ratios returned.","muted"));
        if (groups.unavailable.length) {
            const missing = el("details",null,"s5-all-ratios");
            missing.append(el("summary","Unavailable ratios ("+groups.unavailable.length+")"));
            const grid = el("div",null,"s5-grid s5-detail-grid");
            for (const r of groups.unavailable) grid.append(ratioCard(r, periods));
            missing.append(grid); all.append(missing);
        }
        results.append(all);
        feedback.textContent = "Reporting period: "+data.report_from+" to "+data.report_to;
    }
    async function load(start,end) {
        active?.abort();
        const controller = new AbortController(); active = controller;
        results.replaceChildren(); feedback.textContent="Loading financial dashboard…";
        root.setAttribute("aria-busy","true");
        try {
            const data = await getFinancialDashboard(start,end,controller.signal);
            if (active !== controller) return;
            const earlierPeriods = Array.isArray(data?.ratios) && data.ratios.some(ratio => ratio.value != null)
                ? previousRatioPeriods(data.report_from, data.report_to) : [];
            const history = await Promise.allSettled(earlierPeriods.map(({from,to}) =>
                getFinancialDashboard(from,to,controller.signal)));
            if (active !== controller) return;
            const periods = earlierPeriods.map((period, index) => {
                const ratios = history[index].value?.ratios;
                return {...period, ratios: Array.isArray(ratios) ? ratios : null};
            });
            periods.push({from:data?.report_from, to:data?.report_to, ratios:data?.ratios});
            render(data, periods);
        } catch (error) {
            if (active===controller && error.name!=="AbortError") {
                results.replaceChildren();
                feedback.textContent=error.message || "Unable to load financial dashboard. Try again.";
            }
        } finally { if (active===controller) root.setAttribute("aria-busy","false"); }
    }
    form.addEventListener("submit",e=>{e.preventDefault();load(from.value,to.value);});
    form.querySelector("[data-reset]").addEventListener("click",()=>load("2010-04-01","2010-04-30"));
    from.value = "2010-04-01"; to.value = "2010-04-30";
    load(from.value,to.value);
}
