# Test report

Run on 2026-12-19, branch `feature/saas-phase7`, on a developer Mac (Java 17, Docker for PostgreSQL 16).

## Result

| Check | Command | Result |
|---|---|---|
| Backend build and all tests | `./mvnw verify` | passed, **754 tests, 0 failures, 0 errors, 0 skipped** |
| Line coverage (JaCoCo, floor 66%) | `python3 scripts/ci/check-coverage.py` | **91.3%** |
| Frontend type check | `npx tsc -b` | passed |
| Frontend lint | `npm run lint` | 0 errors, 21 warnings (all older than the SaaS work) |
| Frontend production build | `npm run build:prod` | passed |

## Tests per module

| Module | Tests | Line coverage |
|---|---|---|
| common | 31 | 97.1% |
| auth | 131 | 92.0% |
| notification | 16 | 96.9% |
| platform | 112 | 88.3% |
| tenant | 294 | 91.4% |
| ai | 5 | 98.1% |
| app (every `@SpringBootTest` integration test, 46 classes) | 165 | 93.0% |

Unit tests live in each module; the endpoint integration tests are in `app`. Seven integration test classes run
on a real PostgreSQL 16 (Testcontainers), including the tenant isolation suite and the load test; the rest use H2.
External services are never called: Claude through WireMock, Bolna and Supabase through mocks or a stub server,
email with sending switched off or a mocked mail sender.

## What the suites cover

- **Tenant isolation**: all 13 multi-tenancy cases of the requirements on PostgreSQL, two agencies, pool of 2
  (`TenantIsolationIntegrationTest`).
- **Load**: 30 agencies writing and reading at once through 5 connections; each sees only its own leads
  (`ManyTenantsLoadIntegrationTest`). Latest run: 300 requests in 160 ms, p50 4 ms, p95 18 ms, max 30 ms.
- **Security**: permission on every endpoint, viewers cannot change records, session revocation on the next
  request, lockout and rate limits, refresh token reuse, security headers, metrics token.
- **Architecture rules** (`ModuleArchitectureTest`, ArchUnit): modules isolated, no field injection, no
  RestTemplate or WebClient, controllers never return entities.
- **Billing**: subscription state moves, invoices and GST, UPI payment confirm/reject/refund, plan limits.
- **AI calling**: provider webhooks, outcomes, compliance, campaigns, analytics, lead scoring with Claude mocked.
- **Scenarios**: sign-up to first sign-in (A), invite an agent who sees only their records (B), and the
  deactivation, billing and calling flows.

## Checked by hand in the browser (local, H2)

Every SaaS step was opened in the web app after it was built: sign-up, invitations, roles, billing with UPI,
notifications, imports, reports, documents, AI calls with the sandbox provider, campaigns, the AI dashboard and the
lead AI insight panel (against a local Claude stub).

## Not tested

- A live Bolna call, real Supabase storage, real SMTP delivery and a real Claude call: each needs vinay's
  credentials and go-ahead.
- Behaviour on Neon and Render (network latency, cold starts): re-run the load test and the smoke test in
  `RUNBOOK.md` on preprod.
- The Neon restore drill (needs the Neon console).
