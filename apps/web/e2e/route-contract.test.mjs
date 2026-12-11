import assert from "node:assert/strict";
import { after, before, test } from "node:test";
import { DELETE, GET, POST } from "../app/backend/[...path]/route.ts";

const originalFetch = globalThis.fetch;
const originalOrigin = process.env.TICKETING_API_ORIGIN;

before(() => { process.env.TICKETING_API_ORIGIN = "https://api.example.test"; });
after(() => {
  globalThis.fetch = originalFetch;
  if (originalOrigin === undefined) delete process.env.TICKETING_API_ORIGIN;
  else process.env.TICKETING_API_ORIGIN = originalOrigin;
});

test("forwards only API contract headers, query, and request body", async () => {
  let captured;
  globalThis.fetch = async (url, init) => {
    captured = { url: String(url), init };
    return new Response('{"reservationId":42}', {
      status: 201,
      headers: { "Content-Type": "application/json", Location: "/api/reservations/42" },
    });
  };
  const response = await POST(new Request("https://web.example.test/backend/reservations?source=demo", {
    method: "POST",
    headers: {
      Accept: "application/json", Authorization: "Basic c3ludGhldGlj",
      "Content-Type": "application/json", "X-Queue-Token": "synthetic-queue",
      "Idempotency-Key": "synthetic-key", Cookie: "should-not-forward=1",
    },
    body: '{"seatId":301}',
  }), { params: Promise.resolve({ path: ["reservations"] }) });

  assert.equal(captured.url, "https://api.example.test/api/reservations?source=demo");
  assert.equal(captured.init.method, "POST");
  assert.equal(captured.init.headers.get("authorization"), "Basic c3ludGhldGlj");
  assert.equal(captured.init.headers.get("x-queue-token"), "synthetic-queue");
  assert.equal(captured.init.headers.get("idempotency-key"), "synthetic-key");
  assert.equal(captured.init.headers.get("cookie"), null);
  assert.equal(new TextDecoder().decode(captured.init.body), '{"seatId":301}');
  assert.equal(response.status, 201);
  assert.equal(response.headers.get("location"), "/api/reservations/42");
  assert.equal(response.headers.get("cache-control"), "no-store");
  assert.deepEqual(await response.json(), { reservationId: 42 });
});

test("preserves upstream errors and Retry-After without caching", async () => {
  globalThis.fetch = async () => new Response('{"code":"RATE_LIMITED","message":"wait"}', {
    status: 429, headers: { "Content-Type": "application/json", "Retry-After": "3" },
  });
  const response = await GET(new Request("https://web.example.test/backend/events"), {
    params: Promise.resolve({ path: ["events"] }),
  });
  assert.equal(response.status, 429);
  assert.equal(response.headers.get("retry-after"), "3");
  assert.equal(response.headers.get("content-type"), "application/json");
  assert.equal(response.headers.get("cache-control"), "no-store");
  assert.deepEqual(await response.json(), { code: "RATE_LIMITED", message: "wait" });
});

test("reports connection failure as a contract-shaped 502", async () => {
  globalThis.fetch = async () => { throw new Error("synthetic connection failure"); };
  const response = await DELETE(new Request("https://web.example.test/backend/reservations/42", {
    method: "DELETE",
  }), { params: Promise.resolve({ path: ["reservations", "42"] }) });
  assert.equal(response.status, 502);
  assert.equal(response.headers.get("cache-control"), "no-store");
  assert.equal((await response.json()).code, "BACKEND_UNAVAILABLE");
});
