export function formatRatio(value, unit) {
    if (value === null || value === undefined || value === "" || !Number.isFinite(Number(value))) return "N/A";
    const n = Number(value);
    if (unit === "PERCENT") return (n * 100).toFixed(2) + "%";
    if (unit === "MULTIPLE") return n.toFixed(2) + "x";
    if (unit === "DAYS") return n.toFixed(2) + " days";
    if (unit === "CURRENCY") return formatMoney(n);
    return n.toFixed(2);
}
export function formatMoney(value) {
    if (value === null || value === undefined || value === "" || !Number.isFinite(Number(value))) return "N/A";
    return new Intl.NumberFormat("en-US", {style:"currency",currency:"USD"}).format(Number(value));
}
export function statusInfo(status) {
    return ({
        GREEN: {label:"Good", className:"green"},
        YELLOW: {label:"Borderline / warning", className:"yellow"},
        RED: {label:"Needs closer look", className:"red"},
        NOT_AVAILABLE: {label:"Not available", className:"neutral"},
        NOT_RATED: {label:"No applicable benchmark", className:"neutral"},
        UNRATED: {label:"No applicable benchmark", className:"neutral"}
    })[status] || {label:"Not rated", className:"neutral"};
}
export function periodQuery(from, to) {
    if (!from && !to) return "";
    if (!from || !to || from > to) throw new Error("Choose both reporting dates in chronological order.");
    return "?" + new URLSearchParams({from,to}).toString();
}

// Keep the first view compact, while surfacing any warning/red ratio even outside the six featured measures.
export const FEATURED_RATIO_CODES = ["CURRENT_RATIO","ROA","ROE","NET_MARGIN","ASSET_TURNOVER","QUICK_RATIO"];
export function dashboardRatioGroups(ratios) {
    const featured = FEATURED_RATIO_CODES.map(code => ratios.find(r => r.ratio_code === code)).filter(Boolean);
    const attention = ratios.filter(r => ["YELLOW","RED"].includes(r.status) && !FEATURED_RATIO_CODES.includes(r.ratio_code));
    const available = ratios.filter(r => r.value != null);
    return {featured,attention,available,unavailable:ratios.filter(r => r.value == null)};
}
