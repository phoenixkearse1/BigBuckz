import test from "node:test";
import assert from "node:assert/strict";

test("accounting report utility resolves its API dependency and can load", async () => {
  globalThis.window = { location: { hostname: "localhost" } };
  const reports = await import("../../frontend/js/report-utils.js");
  assert.equal(typeof reports.reportRequest, "function");
  assert.equal(typeof reports.exportRows, "function");
  assert.equal(reports.money(123.45), "$123.45");
});
