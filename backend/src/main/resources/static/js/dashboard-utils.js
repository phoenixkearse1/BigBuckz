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

export function previousRatioPeriods(from, to) {
    const first = Date.parse(from + "T00:00:00Z");
    const last = Date.parse(to + "T00:00:00Z");
    const day = 86400000;
    const duration = last - first + day;
    if (!Number.isFinite(duration) || duration < day) return [];

    const periods = [];
    for (let offset = 3; offset >= 1; offset--) {
        const start = first - offset * duration;
        if (start < Date.parse("0001-01-01T00:00:00Z")) continue;
        periods.push({
            from: new Date(start).toISOString().slice(0, 10),
            to: new Date(start + duration - day).toISOString().slice(0, 10)
        });
    }
    return periods;
}

export function ratioTrendPoints(ratio, periods) {
    return periods.map(period => {
        const value = period.ratios?.find(row => row.ratio_code === ratio.ratio_code)?.value;
        return formatRatio(value, ratio.unit) === "N/A" ? null : Number(value);
    });
}

// Keep the first view compact, while surfacing any warning/red ratio even outside the six featured measures.
export const FEATURED_RATIO_CODES = ["CURRENT_RATIO","ROA","ROE","NET_MARGIN","ASSET_TURNOVER","QUICK_RATIO"];
export function dashboardRatioGroups(ratios) {
    const featured = FEATURED_RATIO_CODES.map(code => ratios.find(r => r.ratio_code === code)).filter(Boolean);
    const attention = ratios.filter(r => ["YELLOW","RED"].includes(r.status) && !FEATURED_RATIO_CODES.includes(r.ratio_code));
    const available = ratios.filter(r => r.value != null);
    return {featured,attention,available,unavailable:ratios.filter(r => r.value == null)};
}
