import test, { beforeEach } from "node:test";
import assert from "node:assert/strict";

globalThis.window = { location: { hostname: "localhost" } };
const { request, api, API_BASE_URL } = await import("../../frontend/js/api.js");
let calls;

beforeEach(() => { calls = []; });

function replies(...items) {
  globalThis.fetch = async (url, options) => {
    calls.push({ url, options });
    assert.ok(items.length, "Unexpected extra request (possibly a replay)");
    const item = items.shift();
    if (item instanceof Error) throw item;
    const status = item.status || 200;
    return new Response(status === 204 ? null : JSON.stringify(item.body), {
      status, headers: { "Content-Type": "application/json" }
    });
  };
}
const token = value => ({ body: { token: value, headerName: "X-CSRF-TOKEN" } });

test("account writes fetch a credentialed uncached token and preserve body/custom headers", async () => {
  replies(token("fixture-token"), { body: { accountId: 1 } });
  const body = JSON.stringify({ accountNumber: 1000 });
  assert.deepEqual(await request("/api/accounts", {
    method: "POST", body, headers: { "X-Trace": "fixture", "X-CSRF-TOKEN": "stale" }
  }), { accountId: 1 });
  assert.equal(calls.length, 2);
  assert.equal(calls[0].url, `${API_BASE_URL}/api/auth/csrf`);
  assert.equal(calls[0].options.credentials, "include");
  assert.equal(calls[0].options.cache, "no-store");
  assert.equal(calls[1].options.credentials, "include");
  assert.equal(calls[1].options.body, body);
  assert.equal(calls[1].options.headers["X-CSRF-TOKEN"], "fixture-token");
  assert.equal(calls[1].options.headers["X-Trace"], "fixture");
  assert.equal(calls[1].options.headers["Content-Type"], "application/json");
});

for (const [method, path] of [
  ["POST", "/api/accounts?source=test"], ["put", "/api/accounts/1"],
  ["PUT", "/api/accounts/1/deactivate"], ["PUT", "/api/accounts/1/reactivate"],
  ["PATCH", "/api/accounts/1"], ["DELETE", "/api/accounts/1"]
]) {
  test(`token accompanies ${method} ${path}`, async () => {
    replies(token("next-token"), { status: 204 });
    assert.equal(await request(path, { method }), null);
    assert.equal(calls.length, 2);
    assert.equal(calls[1].options.headers["X-CSRF-TOKEN"], "next-token");
  });
}

for (const [path, method] of [
  ["/api/accounts", "GET"], ["/api/accounts/1", "HEAD"], ["/api/accounts", "OPTIONS"],
  ["/api/accounts-summary", "POST"], ["/api/admin/users", "POST"]
]) {
  test(`${method} ${path} preserves existing non-CSRF request flow`, async () => {
    replies({ body: [] });
    await request(path, { method });
    assert.equal(calls.length, 1);
    assert.equal(calls[0].options.headers["X-CSRF-TOKEN"], undefined);
  });
}

test("tokens are freshly fetched across login/logout rather than cached", async () => {
  replies(token("before"), { body: {} }, { body: { role: "ADMIN" } },
    token("after-login"), { body: {} }, { body: { message: "Logged out successfully." } },
    token("after-logout"), { status: 403, body: { error: "Access denied." } });
  await request("/api/accounts", { method: "POST" });
  await api.login("fixture-user", "fixture-password");
  await request("/api/accounts/1", { method: "PUT" });
  await api.logout();
  await assert.rejects(request("/api/accounts/1", { method: "PUT" }), /Access denied/);
  const writes = calls.filter(call => call.url.includes("/api/accounts"));
  assert.deepEqual(writes.map(call => call.options.headers["X-CSRF-TOKEN"]),
    ["before", "after-login", "after-logout"]);
  assert.equal(calls.filter(call => call.url.endsWith("/api/auth/csrf")).length, 3);
});

test("bootstrap failure prevents the account write", async () => {
  replies({ status: 503, body: { error: "Unable to validate your session. Please try again." } });
  await assert.rejects(request("/api/accounts", { method: "POST" }), /Unable to validate your session/);
  assert.equal(calls.length, 1);
});

for (const body of [null, {}, { token: "", headerName: "X-CSRF-TOKEN" },
  { token: "fixture-token" }, { token: 1, headerName: "X-CSRF-TOKEN" }]) {
  test(`malformed bootstrap prevents writes: ${JSON.stringify(body)}`, async () => {
    replies({ body });
    await assert.rejects(request("/api/accounts", { method: "POST" }), /Unable to prepare the account request/);
    assert.equal(calls.length, 1);
  });
}

test("rejected mutations are not automatically replayed", async () => {
  replies(token("fixture-token"), { status: 403, body: { error: "Invalid or missing CSRF token." } });
  await assert.rejects(request("/api/accounts/1/deactivate", { method: "PUT" }), /Invalid or missing CSRF token/);
  assert.equal(calls.length, 2);
});

test("network failure while fetching token prevents writes", async () => {
  replies(new Error("Network unavailable"));
  await assert.rejects(request("/api/accounts", { method: "POST" }), /Network unavailable/);
  assert.equal(calls.length, 1);
});
