import test, { beforeEach } from "node:test";
import assert from "node:assert/strict";

// Contract tests exercise the real Sprint 3 API client, without production writes.
// Each case verifies the HTTP method, route, credentials, CSRF and response handling.
globalThis.window = { location: { hostname: "localhost" } };
const { journalApi } = await import("../../frontend/js/journal-api.js");
const base = "http://localhost:8080";
let calls = [], responses = [];
beforeEach(() => {
  calls = [];
  responses = [];
  globalThis.fetch = async (url, options = {}) => {
    calls.push({ url, options });
    const reply = responses.shift();
    assert.ok(reply, "Unexpected HTTP request");
    if (reply.error) throw reply.error;
    return new Response(reply.body === undefined ? null : JSON.stringify(reply.body), {
      status: reply.status || 200, headers: { "Content-Type": reply.type || "application/json" }
    });
  };
});
function mock(method, data = { ok: true }, status = 200) {
  if (!["GET", "HEAD", "OPTIONS", "TRACE"].includes(method)) {
    responses.push({ body: { token: "fresh-token", headerName: "X-CSRF-TOKEN" } });
  }
  responses.push({ body: data, status });
}
function verify(method, path) {
  const call = calls.at(-1);
  assert.equal(call.url, base + path);
  assert.equal(call.options.method, method);
  assert.equal(call.options.credentials, "include");
  assert.equal(calls.length, ["GET", "HEAD", "OPTIONS", "TRACE"].includes(method) ? 1 : 2);
  if (method !== "GET") {
    assert.equal(calls[0].url, base + "/api/auth/csrf");
    assert.equal(calls[0].options.cache, "no-store");
    assert.equal(calls[0].options.credentials, "include");
    assert.equal(call.options.headers["X-CSRF-TOKEN"], "fresh-token");
  } else {
    assert.equal(call.options.headers["X-CSRF-TOKEN"], undefined);
  }
}
// 17 independent endpoint contracts exercised with 6 realistic identifiers = 102 cases.
const contracts = [
  ["getJournal", "GET", id => `/api/journals/${id}`, id => [id]],
  ["createJournal", "POST", () => "/api/journals", id => [{ entryDate: "2026-11-02", description: `journal ${id}` }]],
  ["updateJournal", "PUT", id => `/api/journals/${id}`, id => [id, { entryDate: "2026-11-02", description: "updated" }]],
  ["addLine", "POST", id => `/api/journals/${id}/lines`, id => [id, { lineNumber: 1, accountId: 2, side: "DEBIT", amount: "10.00" }]],
  ["updateLine", "PUT", id => `/api/journals/${id}/lines/3`, id => [id, 3, { lineNumber: 1, accountId: 2, side: "CREDIT", amount: "10.00" }]],
  ["deleteLine", "DELETE", id => `/api/journals/${id}/lines/3`, id => [id, 3]],
  ["resetJournal", "PUT", id => `/api/journals/${id}/reset`, id => [id]],
  ["submitJournal", "PUT", id => `/api/journals/${id}/submit`, id => [id]],
  ["approveJournal", "PUT", id => `/api/journals/${id}/approve`, id => [id]],
  ["rejectJournal", "PUT", id => `/api/journals/${id}/reject`, id => [id, "Incorrect category"]],
  ["getAttachments", "GET", id => `/api/journals/${id}/attachments`, id => [id]],
  ["uploadAttachment", "POST", id => `/api/journals/${id}/attachments`, id => [id, new Blob(["fixture"], { type: "text/plain" })]],
  ["getLedger", "GET", id => `/api/accounts/${id}/ledger`, id => [id]],
  ["getEmailRecipients", "GET", id => `/api/accounts/${id}/email-recipients`, id => [id]],
  ["sendAccountEmail", "POST", id => `/api/accounts/${id}/email`, id => [id, { subject: "Test", body: "Hello", recipients: [] }]],
  ["getJournals", "GET", () => "/api/journals", () => []],
  ["downloadAttachment", "GET", id => `/api/journals/${id}/attachments/3/download`, id => [id, 3]]
];
for (const [name, method, path, args] of contracts) {
  for (const id of [1, 2, 7, 42, 100, 999]) {
    test(`Sprint3 ${name} identifier ${id}: route, method, credentials and CSRF`, async () => {
      if (name === "downloadAttachment") {
        responses.push({ body: { content: "fixture" }, type: "application/octet-stream" });
      } else mock(method);
      const result = await journalApi[name](...args(id));
      verify(method, path(id));
      if (name === "uploadAttachment")
        assert.ok(calls.at(-1).options.body instanceof FormData, "upload should use multipart FormData");
      else if (name === "downloadAttachment")
        assert.ok(result.blob instanceof Blob, "download should return a Blob");
      else if (method !== "GET" && name !== "deleteLine" && name !== "resetJournal" && name !== "submitJournal" && name !== "approveJournal")
        assert.equal(calls.at(-1).options.headers["Content-Type"], "application/json");
      if (name === "rejectJournal")
        assert.deepEqual(JSON.parse(calls.at(-1).options.body), { rejectionComment: "Incorrect category" });
    });
  }
}
// Query filters are tested independently and must remain URL-encoded.
for (const [field, value, expected] of [
  ["status", "PENDING", "PENDING"], ["status", "REJECTED", "REJECTED"],
  ["status", "APPROVED", "APPROVED"], ["status", "DRAFT", "DRAFT"],
  ["from", "2026-01-01", "2026-01-01"], ["from", "2026-12-31", "2026-12-31"],
  ["to", "2026-01-01", "2026-01-01"], ["to", "2026-12-31", "2026-12-31"],
  ["accountName", "Cash & Equivalents", "Cash & Equivalents"],
  ["accountName", "Accounts Receivable", "Accounts Receivable"],
  ["accountName", "A+B", "A+B"], ["accountName", "  Cash  ", "Cash"],
  ["amount", "0.01", "0.01"], ["amount", "12.34", "12.34"],
  ["amount", "999999.99", "999999.99"], ["limit", 1, "1"],
  ["limit", 100, "100"], ["limit", 500, "500"],
  ["offset", 0, "0"], ["offset", 25, "25"],
  ["offset", 500, "500"], ["offset", 999, "999"],
  ["status", "", null], ["accountName", "   ", null]
]) {
  test(`Sprint3 journal query filter ${field} = ${JSON.stringify(value)}`, async () => {
    mock("GET", []);
    await journalApi.getJournals({ [field]: value });
    const url = new URL(calls[0].url);
    assert.equal(url.pathname, "/api/journals");
    assert.equal(url.searchParams.get(field), expected);
    assert.equal(calls.length, 1);
  });
}
for (const [field, value, expected] of [
  ["from", "2026-01-01", "2026-01-01"],
  ["to", "2026-12-31", "2026-12-31"],
  ["accountName", "Office Supplies", "Office Supplies"],
  ["amount", "19.99", "19.99"], ["limit", 50, "50"],
  ["offset", 0, "0"], ["offset", 30, "30"],
  ["accountName", "", null], ["amount", null, null]
]) {
  test(`Sprint3 ledger query filter ${field} = ${JSON.stringify(value)}`, async () => {
    mock("GET");
    await journalApi.getLedger(42, { [field]: value });
    const url = new URL(calls[0].url);
    assert.equal(url.pathname, "/api/accounts/42/ledger");
    assert.equal(url.searchParams.get(field), expected);
  });
}
// Authentication, authorization, validation, and network errors must surface without retries.
for (const [status, code] of [
  [400, "INVALID_REQUEST"], [401, "UNAUTHENTICATED"],
  [403, "FORBIDDEN"], [404, "NOT_FOUND"], [409, "CONFLICT"],
  [413, "FILE_TOO_LARGE"], [415, "UNSUPPORTED_MEDIA_TYPE"],
  [422, "JRN007"], [429, "RATE_LIMITED"], [500, "INTERNAL_ERROR"],
  [502, "BAD_GATEWAY"], [503, "SERVICE_UNAVAILABLE"]
]) {
  test(`Sprint3 read error ${status} propagates code and status`, async () => {
    responses.push({ status, body: { error: "Fixture error", code } });
    await assert.rejects(journalApi.getJournal(5), e => {
      assert.equal(e.status, status);
      assert.equal(e.code, code);
      assert.match(e.message, /Fixture error/);
      return true;
    });
    assert.equal(calls.length, 1, "read must not retry");
  });
}
for (const [status, code] of [[401, "UNAUTHENTICATED"], [403, "CSRF_INVALID"], [500, "SERVER_ERROR"]]) {
  test(`Sprint3 mutation error ${status} does not replay writes`, async () => {
    responses.push({ body: { token: "fresh-token", headerName: "X-CSRF-TOKEN" } });
    responses.push({ status, body: { error: "Mutation blocked", code } });
    await assert.rejects(journalApi.submitJournal(8), e => e.status === status && e.code === code);
    assert.equal(calls.length, 2);
  });
}
test("Sprint3 failed CSRF bootstrap prevents any mutation", async () => {
  responses.push({ status: 403, body: { error: "Session expired" } });
  await assert.rejects(journalApi.approveJournal(4), /Session expired/);
  assert.equal(calls.length, 1);
});
test("Sprint3 malformed CSRF bootstrap prevents any mutation", async () => {
  responses.push({ body: { token: "", headerName: "" } });
  await assert.rejects(journalApi.addLine(2, {}), /Unable to prepare the request/);
  assert.equal(calls.length, 1);
});
test("Sprint3 204 response is null", async () => {
  responses.push({ status: 204 });
  assert.equal(await journalApi.getAttachments(4), null);
});
test("Sprint3 network error propagates without retry", async () => {
  responses.push({ error: new Error("offline") });
  await assert.rejects(journalApi.getJournals(), /offline/);
  assert.equal(calls.length, 1);
});
