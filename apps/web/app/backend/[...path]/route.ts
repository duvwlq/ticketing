export const runtime = "nodejs";
export const dynamic = "force-dynamic";

type RouteContext = { params: Promise<{ path: string[] }> };

const forwardedRequestHeaders = ["accept", "authorization", "content-type", "idempotency-key", "x-queue-token"];
const forwardedResponseHeaders = ["content-type", "retry-after", "location"];

async function proxy(request: Request, context: RouteContext): Promise<Response> {
  const { path } = await context.params;
  if (!path.length || path.some((segment) => segment === "." || segment === ".." || segment.includes("/"))) {
    return new Response(null, { status: 400 });
  }

  const apiOrigin = process.env.TICKETING_API_ORIGIN ?? "http://localhost:8090";
  const upstreamUrl = new URL(`/api/${path.map(encodeURIComponent).join("/")}`, apiOrigin);
  upstreamUrl.search = new URL(request.url).search;
  const headers = new Headers();
  for (const name of forwardedRequestHeaders) {
    const value = request.headers.get(name);
    if (value !== null) headers.set(name, value);
  }

  try {
    const response = await fetch(upstreamUrl, {
      method: request.method,
      headers,
      body: request.method === "GET" || request.method === "HEAD" ? undefined : await request.arrayBuffer(),
      cache: "no-store",
      redirect: "manual",
    });
    const responseHeaders = new Headers();
    for (const name of forwardedResponseHeaders) {
      const value = response.headers.get(name);
      if (value !== null) responseHeaders.set(name, value);
    }
    responseHeaders.set("cache-control", "no-store");
    return new Response(response.body, { status: response.status, headers: responseHeaders });
  } catch {
    return Response.json(
      { code: "BACKEND_UNAVAILABLE", message: "Backend request failed", timestamp: new Date().toISOString() },
      { status: 502, headers: { "cache-control": "no-store" } },
    );
  }
}

export const GET = proxy;
export const POST = proxy;
export const PUT = proxy;
export const PATCH = proxy;
export const DELETE = proxy;
