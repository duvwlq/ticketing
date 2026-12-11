# StageFlow web flow validation — 2026-12-09

## Source and scope

- Public backend base: `master` `0ebfeb3a2f4e507e28e256285715c8e6f60e9725`, merged [PR #1](https://github.com/duvwlq/ticketing/pull/1).
- Web integration code snapshot: draft [PR #2](https://github.com/duvwlq/ticketing/pull/2), previously verified at `d0bd43d3d5ef2cf90a400c3b36ffd2ae08761ec6`. The final PR HEAD and CI run must be checked again after this Windows proxy fix.
- The original local worktree stayed at `codex/readme-portfolio` / `5744fa3c`, with 4 modified, 171 deleted, and 690 untracked paths at the start. Work was done in a separate checkout; no reset, clean, stage, or commit occurred in the original.
- Browser demo uses synthetic users and a disposable MySQL database. No real payment processor, Redis data migration, production user, or deployment was involved.

## Code and boundaries

`apps/web` adds a Next.js 15.5.21 browser demo. A server Route Handler maps `/backend/:path*` to Spring Boot `/api/:path*` using `TICKETING_API_ORIGIN` at runtime. It forwards the API contract headers (`Authorization`, `Idempotency-Key`, `X-Queue-Token`, `Accept`, and `Content-Type`) and response `Content-Type`/`Retry-After`, without caching. The API client omits Authorization from public event and seat reads and sends synthetic Basic credentials only for queue, reservation, payment, and demo operator calls. The principal is resolved by the backend; browser request bodies do not choose a reservation owner. Browser credentials are tab-scoped `sessionStorage`, suitable only for this synthetic demo.

The E2E runner creates a random-name `mysql:8.4.8` container with a dynamic loopback port, passes random temporary user/operator passwords, starts the backend and web on ports 8095/3600, scans Playwright artifacts for those credentials, and removes only its own container. Tests cover admission, reservation/payment transitions, expiration, same-seat conflict, wrong-owner access, rate-limit feedback, and a 390 px overflow check. The GitHub workflow runs the web suite on the exact PR HEAD alongside the backend and MySQL atomicity jobs.

## Observed validation

| Environment | Commands / source | Result |
| --- | --- | --- |
| Windows x64 10.0.26300, Node 24.12.0, Java 21.0.9 | Isolated checkout; `npm ci`, `npm run lint`, `npm run typecheck`, `npm run build` | All passed. |
| Windows x64, old Next external rewrite | `npm run test:e2e` with task-owned MySQL | Reproduced 1/3. The browser saw `ERR_CONNECTION_RESET` on `/backend` while the corresponding Spring `/api` requests completed with `200`. A separate diagnostic made 60 direct API requests successfully but only 58/60 through the rewrite; under 200-request bursts, direct API was 200/200 and rewrite was 120/200. |
| Same Windows host, server Route Handler | `npm run test:e2e -- core-flow.spec.ts`; diagnostic direct/proxy requests | Browser E2E **3/3 passed**. Diagnostic: direct API 60/60 and 200/200; server route 60/60 and 200/200; browser route 60/60. Initial E2E 2/3 exposed an omitted `Idempotency-Key` header; it was forwarded before the final 3/3 run. One local successful run does not establish stability under every load. |
| GitHub Actions Ubuntu, Node 24, Java 17, code HEAD `d0bd43d` before Route Handler | [run 48236915583](https://github.com/duvwlq/ticketing/actions/runs/48236915583): locked install, lint, typecheck, build, browser E2E with disposable MySQL 8.4.8 | Web E2E 3/3, backend-tests and MySQL atomicity jobs passed. The new Route Handler needs its own exact-head CI run. |
| GitHub Actions Ubuntu, Route Handler HEAD `d2f8d6e` | [run 48294685332](https://github.com/duvwlq/ticketing/actions/runs/48294685332) | Backend and MySQL jobs passed; web E2E failed 1/3 with `502` from the server Route Handler. The Linux Playwright command set `TICKETING_API_ORIGIN` for `npm run build` only, not for `next start`; the runtime route fell back to port 8090. The runner now exports the variable for both commands and needs a new CI run. |
| GitHub Actions Ubuntu, corrected runtime origin HEAD `8f7589a` | [run 48295441997](https://github.com/duvwlq/ticketing/actions/runs/48295441997) | Backend, MySQL atomicity and web-flow jobs all passed; browser E2E 3/3. |
| Windows Node 24, isolated route contract test on follow-up checkout | `npm run test:route`, `npm run lint`, `npm run typecheck` | Route contract 3/3, lint and typecheck passed. The new test checks Authorization, queue token, idempotency key, query/body, upstream 429 `Retry-After`, no-store, and synthetic connection failure 502. It does not replace a Windows browser E2E run. |

The diagnostic load test was task-local and removed from the PR source after comparison. Raw logs and browser artifacts are not published. The browser flow and direct Route Handler contract test cover different boundaries; retain both results with their exact SHA. A subsequent PR HEAD containing only contract tests requires its own CI confirmation.

## Team review questions

1. Are the forwarded request headers (`Accept`, `Authorization`, `Content-Type`, `Idempotency-Key`, `X-Queue-Token`) the complete supported API contract? The Route Handler deliberately strips cookies and all other client headers.
2. Should `Location` and `Retry-After` be exposed to the browser for all affected endpoints? The route preserves them, while the client currently consumes `Retry-After` for rate-limit feedback.
3. Is a synthetic demo using tab-scoped Basic credentials acceptable for this PR's stated scope? It is not a production authentication design.
