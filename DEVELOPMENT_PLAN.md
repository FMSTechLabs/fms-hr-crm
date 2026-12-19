# FMS HR CRM → multi-tenant SaaS: development plan

_Written 2026-12-15 from the code on `master` (commit `2749f26`, after the modular monolith and Render PRs).
Source requirements: [`docs/saas/SAAS_REQUIREMENTS.md`](docs/saas/SAAS_REQUIREMENTS.md) (the full master prompt, saved as given).
Current behaviour: [`docs/FUNCTIONALITY.md`](docs/FUNCTIONALITY.md)._

This plan covers Phase 0 (assessment) and breaks Phases 1 to 7 into pull-request-sized steps. Each step has
what it builds, the tests that prove it, and when the phase counts as done. Work starts on Phase 1 only after
the open decisions in §4 are settled. §5 covers configurability and the quality gates every phase must pass.

---

## 1. Where the code is today (Phase 0 assessment)

### 1.1 Architecture

- One Spring Boot 3.5.4 app (Java 17) built from Maven modules `common`, `auth`, `platform`, `tenant`, `app` (the older `lead` recruitment module was removed on 2026-12-18).
  Modules talk through interfaces in `common.api`. Deployed to Render (Docker) with Neon Postgres.
- **Database strategy today is schema per module, not schema per tenant.** There are four schemas
  (`auth`, `platform`, `tenant`, `lead`). Every tenant's CRM rows live together in the `tenant` schema and are
  separated by a `tenant_id` column (UUID) taken from the JWT. Entities hard-code their schema with
  `@Table(schema = TenantSchema.NAME)`.
- Each module runs its own Liquibase changelog in its own schema through a `<module>Liquibase` bean.

### 1.2 Tables by module

| Schema | Tables | Target home |
|---|---|---|
| `auth` | `users` (has `tenant_id`, `role`, `user_type`: one tenant per user), `refresh_tokens` | Identity schema (global) |
| `platform` | `tenants` (plan, status, subscription and licence columns all on one row), `audit_logs` | Platform schema (split into plans, subscriptions, licences, usage…) |
| `tenant` | `tenant_users`, `teams`, `office_locations`, `company_settings`, `leads`, `clients`, `properties`, `appointments`, `deals`, `tasks`, `notes`, `voice_provider_configs`, `voice_cost_configurations`, `voice_calls`, `voice_call_events`, `voice_call_transcripts`, `voice_jobs`, `voice_webhook_events` | One `tenant_<n>` schema per tenant (`tenant_users` becomes `tenant_memberships`) |
| `lead` | `leads`, `recruiters` (older recruitment module) | Removed 2026-12-18 (vinay: not needed; the tenant CRM has leads) |

### 1.3 Identity and security today

- Login with email and password (BCrypt), access JWT 15 min, refresh token 7 days with rotation and logout revocation.
- JWT carries `sub`, `userId`, `role`, `tenantId`, `userType`. Tenant isolation is a `WHERE tenant_id = :fromJwt` in each query.
- Suspended or inactive users and tenants are blocked **at login**. An access token already issued stays valid
  for up to 15 minutes after a suspension (JWT is the only check on each request).
- Roles: platform `PLATFORM_ADMIN`, `PLATFORM_AGENT`, `PLATFORM_VIEWER`; tenant `TENANT_ADMIN`, `TENANT_AGENT`, `TENANT_VIEWER`.
  No permissions layer; checks are by role on URL patterns and in services.
- New users get a **temporary password by email** (to be replaced by invitations).
- Welcome email goes through an `@Async` listener: if the app restarts before it sends, the email is lost (no outbox).

### 1.4 Defects and risks found

| # | Finding | Fixed in |
|---|---|---|
| D1 | Deleting a tenant user removes the profile but leaves the login working | Phase 2 (and a quick fix in Phase 1.1) |
| D2 | Refresh tokens are stored in plain text (`refresh_tokens.token`); a DB leak exposes live sessions | Phase 2 |
| D3 | Suspension, deactivation and password reset do not cut off an access token already issued | Phase 1 (session check per request) |
| D4 | Temporary passwords sent by email | Phase 2 |
| D5 | Welcome email can be lost on restart | Fixed in Phase 5.1: all email goes through the notification outbox |
| D6 | `application.yaml` has a fallback `JWT_SECRET`; a missing env var in prod would silently use a public key | Phase 1.1 (fail start-up outside h2/local) |
| D7 | No rate limiting or lockout on `/auth/login` | Phase 2 |
| R1 | The voice job worker and webhooks read across all tenants in one schema; with schema per tenant they need a tenant to run in | Phase 1.5 |
| R2 | Voice webhook URLs are keyed by provider-config id, which is only unique inside one tenant after the split | Phase 1.5 (opaque webhook key in platform) |
| R3 | Neon free/starter compute has a connection limit; one pool shared by all tenants is required (no pool per tenant) | Phase 1 design |
| R4 | Render instance has 512 MB; Hibernate metadata per tenant must not grow with tenant count | Phase 1 design (one persistence unit) |

### 1.5 Already built that the SaaS keeps

Tenant CRUD with activate/suspend/deactivate, plans `STARTER`/`PROFESSIONAL`/`ENTERPRISE`, trial, renew, cancel,
upgrade/downgrade, licence limits (agents/viewers) enforced server-side, platform audit log, support reset/unlock,
the full real-estate CRM, AI Calling Centre Phases 1–2 (Sandbox, Bolna, pricing, durable job queue, webhooks),
and 40 test classes. See `docs/FUNCTIONALITY.md` for the endpoint and page inventory.

---

## 2. Target architecture (summary)

The full write-up goes into `docs/SAAS_ARCHITECTURE.md` during Phase 1.

### 2.1 Schemas

| Schema | Holds | Migrated by |
|---|---|---|
| `platform` | tenants, tenant_status_history, provisioning runs, tenant schema registry and migration history, plans, plan_features, subscriptions, subscription_history, invoices, payments, payment_events, licence_allocations, tenant_usage, platform audit, support tickets, feature flags, outbox | Platform changelog, once per deploy |
| `identity` (today `auth`, see decision Q2) | users (global identity, no tenant), credentials, refresh tokens (hashed), sessions, email verifications, password resets, invitations, login history, tenant_membership_index (user → tenant, role, status) | Identity changelog, once per deploy |
| `tenant_<n>` | memberships detail, roles, permissions, teams, offices, settings, all CRM records, notes, voice config, calls, jobs, notification preferences, tenant audit | Tenant changelog, once per tenant |

Membership lives in two places on purpose: the **index** in identity (who belongs where, used at login and on every
request, no schema switch needed) and the **profile** in the tenant schema (team, office, display data).

### 2.2 How a request reaches the right schema

1. JWT filter authenticates the identity. The token now carries a `sid` (session id) and the **membership id**, not a schema.
2. `TenantContextFilter` loads the session + membership from a short-lived cache (Caffeine, 30 s TTL, evicted on every
   status change through an application event). It rejects the request if the session is revoked, the identity or
   membership is not ACTIVE, or the tenant is not ACTIVE. This fixes D3.
3. The tenant's schema name comes from the `platform` tenant registry (never from the request), is checked against
   `^tenant_[0-9]{5,10}$`, and is placed in `TenantContext` (a ThreadLocal, cleared in `finally`).
4. Hibernate 6 multi-tenancy (`SCHEMA` strategy): a `CurrentTenantIdentifierResolver` reads `TenantContext`; a
   `MultiTenantConnectionProvider` borrows from the **single shared Hikari pool** and runs
   `SET search_path TO "<schema>", public` on borrow and `SET search_path TO public` (a schema with no tables) on release.
   A connection handed back to the pool can therefore never keep Tenant A's schema; a query without a tenant fails
   instead of reading the wrong tenant.
5. Platform and identity entities keep an explicit `@Table(schema = …)`, so they work with or without tenant context.
   Tenant entities drop their explicit schema and follow `search_path`.
6. Async work, the voice job worker, outbox dispatch and webhooks run through one helper,
   `TenantExecutor.runAs(tenantId, work)`, which sets and clears the context. Scheduled jobs loop over ACTIVE tenants.
   No Kafka is used; nothing changes there.

### 2.3 Provisioning

A `ProvisioningService` in `platform` runs a recorded state machine
`PENDING → PROVISIONING → ACTIVE | FAILED` (lifecycle states `SUSPENDED`, `DEACTIVATED`, `DELETION_PENDING`, `DELETED` follow).
Each step is idempotent and recorded in `platform.provisioning_steps`: allocate tenant number and schema name →
`CREATE SCHEMA IF NOT EXISTS` → run the tenant changelog under a Postgres advisory lock keyed by tenant →
seed roles, permissions, settings → create owner membership + invitation → create trial subscription →
enqueue activation email (outbox) → mark ACTIVE. Retries continue from the first unfinished step and never drop data.
A tenant is only usable when the state is ACTIVE.

### 2.4 Tenant Liquibase

`TenantMigrationService` runs the tenant changelog for one schema (`defaultSchemaName = tenant_<n>`, Liquibase's own
tables inside that schema), holding a `pg_advisory_lock`. On start-up it migrates every ACTIVE tenant, records each
result in `platform.tenant_schema_migrations`, and a tenant that fails migration is marked and blocked rather than served
half-migrated. Status is visible on the platform Tenant → Provisioning tab.

---

## 3. Phase plan

Sizes: **S** ≈ 1–2 days, **M** ≈ 3–5 days, **L** ≈ 1–2 weeks of focused work. Each numbered step is one PR,
built and tested (`./mvnw test`, `npm run build`) before review.

### Phase 1 – Multi-tenant foundation (L, the riskiest phase)

| Step | Builds | Size |
|---|---|---|
| 1.1 | Quick safety fixes: D1 (deleting a tenant user disables the login), D6 (no default JWT secret outside h2/local). Write `docs/SAAS_ARCHITECTURE.md` and `docs/SAAS_IMPLEMENTATION_STATUS.md` | S |
| 1.1b | Quality gates from §5.3: GitHub Actions CI (backend verify, frontend lint/typecheck/build, Docker build), JaCoCo floor, ArchUnit module rules, Dependabot + `npm audit` (OWASP dependency-check skipped: it needs an NVD API key and adds minutes per build) | S |
| 1.2 | Testcontainers Postgres for integration tests (schema-per-tenant can't be proven on H2 alone); keep H2 for fast tests | S |
| 1.3 | Identity model: global `users` without tenant, `tenant_membership_index` (unique active membership per user+tenant), `sessions` table, `sid` + membership in the JWT. Old tokens accepted during one release | M |
| 1.4 | Tenant context: `TenantContext`, `TenantContextFilter` with per-request session/membership/tenant checks and cache eviction, Hibernate schema multi-tenancy, connection provider with `search_path` reset, `TenantExecutor` | M |
| 1.5 | Move tenant entities off the fixed schema; tenant changelog runnable per schema; `TenantMigrationService` with advisory lock and history; voice worker loops tenants; voice webhooks use an opaque key from a platform registry | M |
| 1.6 | `ProvisioningService` state machine and retry, platform API `POST /tenants` now provisions a schema; Provisioning tab data API | M |
| 1.7 | ~~Data migration utility~~ **Not needed:** vinay confirmed on 2026-12-15 there is no existing customer data (new application). Old shared `tenant` schema tables are retired by an additive changelog; demo data is re-seeded into a provisioned demo tenant | S |
| 1.8 | Isolation test suite (all 13 cases in the requirements), including concurrent requests across two tenants on a pool of size 2 and a job running for the right tenant | M |

**Done when:** two provisioned tenants on Postgres pass the isolation suite; demo tenant re-seeded into its own schema; all existing tests pass; nothing reads tenant data without a tenant context.

### Phase 2 – User lifecycle and sessions (L)

| Step | Builds | Size |
|---|---|---|
| 2.1 | Invitations: hashed single-use tokens (48 h default, configurable), resend, revoke, duplicate prevention, licence check at invite time; accept page sets password + accepts terms. Temporary-password emails removed (D4) | M |
| 2.2 | Email verification, forgot/reset password (no account enumeration), password strength and history, change password revokes other sessions | M |
| 2.3 | Account and membership states (INVITED … DELETED) with defined meanings; soft delete; last-owner protection | S |
| 2.4 | Sessions: hashed refresh tokens (D2), list and revoke sessions, logout everywhere, login history, lockout after failed attempts, rate limiting on auth endpoints (Bucket4j, in memory, single instance) (D7) | M |
| 2.5 | Roles and permissions: permission catalogue, default role→permission mapping, new roles mapped from old ones (`TENANT_ADMIN`→`TENANT_ADMIN`, `TENANT_AGENT`→`SALES_AGENT`, `TENANT_VIEWER`→`TENANT_VIEWER`, plus `TENANT_OWNER` for each tenant's first admin; platform `PLATFORM_AGENT`→`PLATFORM_SUPPORT`), `@PreAuthorize` permission checks, custom tenant roles, team-level record rules | L |
| 2.6 | Multi-tenant membership: tenant picker after login, `POST /auth/switch-tenant` issues a new scoped session | S |
| 2.7 | Frontend: Users & Invitations, Roles, Sessions, Security pages; accept-invitation, verify-email, forgot/reset pages; permission-aware navigation | M |

**Done when:** Scenario B (invite an employee) passes as an integration test; deactivation cuts access on the next request.

### Phase 3 – Public registration and tenant self-service (M–L)

Landing, features, pricing (plans read from the API), registration with captcha-ready abuse protection (rate limit +
honeypot; Cloudflare Turnstile adapter if wanted), idempotent sign-up feeding the provisioning service, customer
account area (company profile, teams, offices, subscription view, usage view, notification settings, audit history,
support requests, data export request, cancellation request), tenant dashboard from real APIs, terms and privacy pages.

**Done when:** Scenario A (new customer registration) passes end to end with the sandbox email provider.

### Phase 4 – Plans, subscriptions, billing (L)

Plans and plan features as data (migrated from today's enum and the licence columns), subscription state machine
(TRIAL, ACTIVE, PAST_DUE, GRACE_PERIOD, SUSPENDED, CANCELLED, EXPIRED) independent of tenant state.

**Payments: manual UPI first (decided by vinay 2026-12-15).** No payment gateway integration for now.

1. Customer picks a plan or a renewal; an invoice is created (status `AWAITING_PAYMENT`).
2. The billing page shows a **UPI QR code** for the invoice amount: a standard `upi://pay?pa=<UPI ID>&pn=<payee name>&am=<amount>&cu=INR&tn=<invoice no>`
   link rendered as a QR (works with GPay, PhonePe, Paytm, any bank app), plus the UPI ID as text and an "open in UPI app" link on mobile.
3. Customer pays in their UPI app, then enters the **UPI transaction id (UTR, 12 digits)**, payment date and optionally a screenshot.
   The payment becomes `PENDING_VERIFICATION`; the same UTR can't be submitted twice (unique constraint).
4. Platform finance/admin sees a **Payments to verify** queue, checks the bank statement, and clicks **Confirm** or **Reject** (with reason).
   Confirm marks the invoice paid, activates or renews the subscription, and emails the receipt; reject notifies the customer.
5. While a payment is pending verification the subscription is not cut off (grace period applies).

The UPI ID, payee name and the QR on/off switch are **platform settings** (admin screen + env default), not code. Initial UPI ID: `vinay.panwar95@icici` (confirmed by vinay 2026-12-16), set as the default value of the setting.
All of this sits behind the `PaymentGateway` interface as `ManualUpiPaymentGateway`, so Razorpay or Stripe can be added later
without touching subscription logic. Invoices with numbering, country-aware tax rules (GST for India), PDF (OpenPDF), email,
history; usage metering (daily aggregation + idempotent event counting) and server-side limit enforcement with clear messages;
scheduled renewal, trial-ending and grace-period jobs.

**Done when:** Scenario D passes with manual UPI: trial → upgrade → QR shown → UTR submitted → admin confirms → subscription
active → invoice emailed; duplicate UTR rejected; unconfirmed payment follows the grace-period policy.

### Phase 5 – Notifications and CRM enhancements (L)

`notification` module (new Maven module): `EmailService`, `EmailProvider` (SMTP now, API providers later),
Thymeleaf HTML + text templates, transactional **outbox** with retry, dead letter and delivery status, preferences,
tenant branding, in-app notifications. All account, subscription and CRM emails from the requirements.
CRM: lead CSV import/export, bulk assign, duplicate detection and merge, activity timeline, Notes screens, client and
property detail pages, appointment calendar and reminders, deal stages/commission reports, task reminders and filters,
reports with CSV and Excel export. Document storage abstraction with a **Supabase Storage** adapter (decided 2026-12-15: private buckets per environment, service key only on the backend, tenant id as the path prefix) with signed URLs, type and
size checks, storage usage counted toward plan limits.

### Phase 6 – AI Calling Centre completion (M–L)

Builds on the existing provider abstraction, no rewrite. Phase 3 of the calling plan (call outcomes update lead status,
follow-up tasks, summaries, timeline, outcome reports), Phase 4 (campaigns, schedules, audiences, pause/resume, limits,
analytics), Phase 5 (notifications, analytics, Claude lead scoring and follow-up suggestions run off the request thread).
Compliance: consent records, do-not-call list, calling-hours per tenant and country, recording consent and retention,
transcript permissions, AI-minute quotas from the plan. **Live Bolna validation only with your account and explicit go-ahead.**

### Phase 7 – Production hardening (M)

Readiness/liveness probes, JSON logs with correlation id, metrics for provisioning, email, payments and calls (Micrometer),
error tracking hook (Sentry-ready), graceful shutdown for workers, security headers and CSP, OpenAPI (springdoc) for all
APIs, Neon backup/restore drill (branch restore) and runbook, load test of schema switching with many tenants,
PDPA and telemarketing (Singapore DNC, India TRAI/DND) controls documented with what still needs legal review,
final `FUNCTIONALITY.md` and test report.

---

## 4. Decisions needed before or during Phase 1

| # | Question | Recommendation |
|---|---|---|
| Q1 | Payment provider | **Decided 2026-12-15:** manual UPI (QR + customer-entered UTR + admin confirmation), no gateway for now; Razorpay/Stripe can be added behind the same interface later |
| Q2 | Rename the `auth` schema to `identity`? | **Keep `auth`** as the identity schema and add the new tables there; a rename on a live database buys nothing and adds risk |
| Q3 | Object storage | **Decided 2026-12-15: Supabase Storage**, behind `StorageProvider` so it can be swapped |
| Q4 | Is there real customer data in prod or preprod yet? | **Answered 2026-12-15: no**, so step 1.7 is a re-seed, not a migration |
| Q5 | Email provider for production | Brevo or Resend over SMTP works today; an API adapter only if you want delivery webhooks |
| Q6 | Render plan once there are many tenants | Starter (512 MB) is enough for Phase 1–3 testing; plan on Standard (2 GB) before paying customers |

## 5. Built to be configurable and hard to break

Goal agreed with vinay on 2026-12-15: a full SaaS product that is as bug-proof as we can make it and highly
configurable, so it can be extended later without rewrites.

### 5.1 Configuration instead of code

| What | Where it lives | Changed by |
|---|---|---|
| Plans, prices, limits, trial length, feature access | `platform.plans`, `platform.plan_features` | Platform admin screen |
| Feature flags (global, per plan, per tenant) | `platform.feature_flags`, read through one `FeatureService` | Platform admin screen |
| Roles and permissions | Permission catalogue in code, role→permission mapping as data per tenant | Tenant admin (custom roles) |
| Lead pipelines, sources, deal stages, task types | Tenant settings tables | Tenant admin |
| Email templates and sender, branding | Template table with defaults in code, tenant overrides | Platform / tenant admin |
| Tax rules by country, invoice numbering | `platform.tax_rules`, `platform.invoice_sequences` | Platform finance |
| Calling hours, consent rules, retention periods | Tenant calling policy with platform defaults | Tenant admin within platform limits |
| Token expiries, invitation expiry, lockout thresholds, rate limits | Typed `@ConfigurationProperties` with env overrides | Deploy config |

Rules: no limit, price, role or status list hard-coded in controllers or React; the frontend reads them from the API.
New providers (payment, email, storage, voice, captcha) plug in through an interface plus a config row, never an `if`
on the provider name in business code.

### 5.2 Extension points

- Provider interfaces: `PaymentGateway`, `EmailProvider`, `StorageProvider`, `VoiceProviderAdapter` (exists), `CaptchaVerifier`.
- Domain events published after commit (`TenantProvisioned`, `UserInvited`, `PaymentSucceeded`, `CallCompleted`…) through the outbox,
  so new features subscribe instead of editing existing services.
- New business areas arrive as new Maven modules talking through `common.api`, as today.
- Versioned APIs: breaking changes go to `/v2`, old routes stay until their consumers move.

### 5.3 Keeping bugs out

| Gate | How |
|---|---|
| Tests on every PR | Unit tests per service method, `@SpringBootTest` per endpoint, isolation suite on real Postgres (Testcontainers), frontend tests (Vitest + Testing Library) for forms and role-based navigation |
| CI | GitHub Actions on every PR: `./mvnw verify`, frontend lint + typecheck + tests + build, Docker build; merge blocked if red |
| Coverage floor | JaCoCo, start at the current level and raise it per phase; new code at least 80% lines on services |
| Static checks | SpotBugs + Error Prone (or Sonar), Dependabot and `npm audit`, `oxlint` and strict TypeScript on the frontend |
| Architecture rules | ArchUnit tests: no module imports another module's classes, controllers never return entities, tenant entities never declare a fixed schema, no field `@Autowired` |
| Database safety | Liquibase changes additive only, checked by a test that runs all changelogs on an empty DB and on a copy with data; no raw SQL outside the migration and schema tools |
| State machines | Tenant, subscription, membership, invitation and call states each have one transition table in code, tested for every allowed and forbidden transition |
| Idempotency | Webhooks and jobs keyed by external event id with unique constraints; duplicate tests for each |
| End-to-end | Playwright tests for scenarios A–E in the requirements, run against the Docker image in CI |
| Release safety | Preprod on its own Neon branch gets every change first; smoke test after each Render deploy; Neon branch snapshot before each prod migration |

Bug-free code can't be guaranteed. These gates make bugs unlikely to reach prod, and easy to find and roll back when one does.

## 6. Ground rules for every phase

- No destructive operation on preprod/prod databases, no live payments and no live AI calls without explicit approval.
- Additive Liquibase changes only; the old `tenant` schema is kept until the migration is signed off.
- Every new endpoint gets a `@SpringBootTest` integration test in `app`, every public service method a unit test.
- `docs/SAAS_IMPLEMENTATION_STATUS.md` is updated in each PR; a requirement is marked TESTED only with a named test.
- Features that need credentials (payment, storage, live Bolna) ship with a sandbox adapter and are listed as unverified until tested with real keys.
