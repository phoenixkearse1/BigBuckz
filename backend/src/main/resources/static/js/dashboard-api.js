import { request } from "./api.js";
import { periodQuery } from "./dashboard-utils.js";
export function getFinancialDashboard(from, to, signal) {
    return request("/api/dashboard/summary" + periodQuery(from,to), {cache:"no-store", signal});
}
