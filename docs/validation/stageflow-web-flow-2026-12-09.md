# StageFlow web flow validation — 2026-12-09

## Source and scope

- Public backend base: `master` `0ebfeb3a2f4e507e28e256285715c8e6f60e9725`, merged [PR #1](https://github.com/duvwlq/ticketing/pull/1).
- Web integration code snapshot: draft [PR #2](https://github.com/duvwlq/ticketing/pull/2), `e0fa9e6a080b1f2fbd3c2b7b8d568e6591873c84`. The final PR HEAD and CI run must be checked again after this documentation update.
- The original local worktree stayed at `codex/readme-portfolio` / `5744fa3c`, with 4 modified, 171 deleted, and 690 untracked paths at the start. Work was done in a separate checkout; no reset, clean, stage, or commit occurred in the original.
- Browser demo uses synthetic users and a disposable MySQL database. No real payment processor, Redis data migration, production user, or deployment was involved.

## Code and boundaries

`apps/web` adds a Next.js 15.5.21 browser demo. `/backend/:path*` rewrites to the Spring Boot `/api/:path*` origin configured at build time. The API client omits Authorization from public event and seat reads and sends synthetic Basic credentials only for queue, reservation, payment, and demo operator calls. The principal is resolved by the backend; browser request bodies do not choose a reservation owner. Browser credentials are tab-scoped `sessionStorage`, suitable only for this synthetic demo.

The E2E runner creates a random-name `mysql:8.4.8` container with a dynamic loopback port, passes random temporary user/operator passwords, starts the backend and web on ports 8095/3600, scans Playwright artifacts for those credentials, and removes only its own container. Tests cover admission, reservation/payment transitions, expiration, same-seat conflict, wrong-owner access, rate-limit feedback, and a 390 px overflow check. The GitHub workflow runs the web suite on the exact PR HEAD alongside the backend and MySQL atomicity jobs.

## Observed validation

| Environment | Commands / source | Result |
| --- | --- | --- |
| Windows x64 10.0.26300, Node 24.12.0, Java 21.0.9 | Isolated checkout; `npm ci`, `npm run lint`, `npm run typecheck`, `npm run build` | All passed. |
| Same Windows host, local Chrome and Playwright Chromium | `npm run test:e2e` with task-owned MySQL; both Next development and production server tried | Not green: runs reached 1/3 or 2/3. `/backend/events` or `/backend/events/1` intermittently returned browser `ERR_CONNECTION_RESET`; one run timed out waiting for the event form. Readiness probes returned HTTP 200 during a failing run. Root cause remains unisolated. Do not cite a local Windows E2E pass. |
| GitHub Actions Ubuntu, Node 24, Java 17, code HEAD `e0fa9e6` | [run 48236306278](https://github.com/duvwlq/ticketing/actions/runs/48236306278): locked install, lint, typecheck, build, browser E2E with disposable MySQL | Web E2E 3/3 passed in 57.7 s; backend-tests and MySQL atomicity jobs also succeeded. The run used the previous runner image tag `mysql:8.4`; this documentation commit pins `8.4.8` and needs its own CI rerun. |

The local Windows failure is not converted into success by the Linux run. CI demonstrates the integrated browser path on its Ubuntu runner, while Windows local proxy stability is a separate follow-up. No raw browser artifacts or test credentials were uploaded by the new web job.
