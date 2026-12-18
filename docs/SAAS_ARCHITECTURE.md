# SaaS architecture

_Started 2026-12-15 (Phase 1, step 1.1). Each section says whether it is **built** or **target** (designed, not built yet).
Requirements: `docs/saas/SAAS_REQUIREMENTS.md`. Plan: `DEVELOPMENT_PLAN.md`. Progress: `docs/SAAS_IMPLEMENTATION_STATUS.md`._

## 1. System architecture (built)

One Spring Boot 3.5.4 application (Java 17), a modular monolith:

| Module | Owns |
|---|---|
| `common` | Shared enums and the `common.api.*` interfaces modules use to call each other |
| `auth` | Identity: logins, JWT, refresh tokens, password changes, invitations |
| `platform` | Tenants, plans, subscriptions, licences, platform audit, support tools |
| `tenant` | Tenant CRM (leads, clients, properties, appointments, deals, tasks, notes), tenant users and teams, settings, AI Calling Centre |
| `app` | The `main` class, configuration, CORS, fallback security, all `@SpringBootTest` tests |

Frontend: React 19 + Vite + TypeScript (`hr-frontend`). Hosting: Render (Docker web service + static site).
Database: Neon PostgreSQL (one database per environment), H2 for offline work. New capabilities (notifications,
billing, storage) arrive as new Maven modules, never as separate services.

## 2. Database schema strategy

**Built today: schema per module.** Schemas `auth`, `platform`, `tenant`. All tenants share the `tenant`
schema and are separated by a `tenant_id` column read from the JWT.

**Target: schema per tenant** (Phase 1, steps 1.3–1.7):

| Schema | Contents |
|---|---|
| `platform` | Tenants, status history, provisioning runs and steps, tenant schema registry, tenant migration history, plans, plan features, subscriptions, invoices, payments, licence allocations, usage, platform audit, support tickets, feature flags, outbox |
| `auth` (the identity schema) | Global users (no tenant column), credentials, hashed refresh tokens, sessions, email verifications, password resets, invitations, login history, membership index |
| `tenant_<n>` | One per tenant: membership profiles, roles, permissions, teams, offices, settings, all CRM records, voice configuration, calls and jobs, notification preferences, tenant audit |

The `auth` schema keeps its name (decision Q2 in the plan): renaming a live schema adds risk and no value.
There is no existing customer data (confirmed 2026-12-15), so the shared `tenant` schema tables are retired and
the demo tenant is re-seeded into its own schema rather than migrated.

## 3. Tenant isolation (built in steps 1.4b and 1.5)

1. The JWT filter authenticates the identity. Tokens carry a session id and a membership id, never a schema.
2. `AccessTokenVerifier` checks session, user, membership and tenant status on every request (cached 10 s, evicted on
   every change, see §6) and stores the verified token on the request. `TenantContextFilter` (common, runs after the
   security filters) reads only that token and sets `TenantContext` for tenant users.
3. The schema name is derived from the tenant id: `tenant_` + its 32 hex digits, validated against
   `^tenant_[0-9a-f]{32}$` (no registry look-up, nothing from the request). `TenantContext` is a ThreadLocal that
   `callAs` always restores in `finally`. The platform module creates the schema when the tenant is created.
4. Hibernate `SCHEMA` multi-tenancy over **one shared Hikari pool** (`app.tenancy.SchemaPerTenantConnectionProvider`).
   The connection provider sets the schema (`search_path` on Postgres) to the tenant schema on borrow and back to the
   empty `no_tenant` schema on release, so a pooled connection can
   never carry one tenant's schema into another tenant's request; a query without a tenant fails instead of reading
   the wrong data.
5. Platform and auth entities keep an explicit `@Table(schema = …)`. Tenant entities have no fixed schema. The
   per-tenant changelogs (each module registers a `TenantChangelog` bean: tenant module `db.changelog-master.xml`)
   run in every tenant schema
   (`TenantSchemaMigrator`): when platform
   creates a tenant (`TenantSchemaApi`) and for all tenants at start-up. The module's shared `tenant` schema keeps
   cross-tenant tables (`db.changelog-shared.xml`: webhook routes) . The tenant tables it held before step 1.5
   are dropped (step 1.7). The empty reference copy of the tenant
   tables lives in schema `tenant_template` (`TenantSchemas.REFERENCE`); Hibernate's start-up validation reads it
   through `getAnyConnection()`, and requests never use it. Module calls into the
   tenant module run as the named tenant in a new transaction, so they get a connection in that schema.
6. Background work (voice job worker, outbox, webhooks, scheduled jobs) runs through `TenantExecutor.runAs(tenant, work)`.
   The voice worker visits each ACTIVE/TRIAL tenant in turn. Voice webhooks carry a random route key
   (`tenant.voice_webhook_routes`) that names the tenant and configuration; the event is processed inside that tenant.
   Request-supplied tenant ids and schema names are never used for authorization or schema selection.

## 4. Identity architecture

**Built:** one `auth.users` row per login, with `tenant_id`, `role` and `user_type`; BCrypt passwords; access JWT
(15 min) and refresh tokens (7 days, rotated). **Since step 1.1:** a tenant user's login follows their tenant status
through `UserAccountApi.setUserStatus` (deleting or suspending a user disables the login and revokes refresh tokens),
and refresh is refused for any user or tenant that is no longer active.

**Built in step 1.3 (auth schema):**

- `users` gained `normalized_email` (unique; every look-up uses it, so login ignores case and spaces),
  `email_verified`, `last_login_at`, `password_changed_at`. `tenant_id` and `role` stay for compatibility.
- `tenant_memberships`: one row per identity and tenant (unique), with the tenant role and a status
  (INVITED, ACTIVE, SUSPENDED, DEACTIVATED). A tenant admin suspending or deleting a user changes the membership,
  not just the login. Missing memberships are created on start-up (`IdentityBackfill`) and at login.
- `user_sessions`: one per signed-in device, with IP, user agent, expiry and the reason it ended. Access tokens
  carry `sid` (session) and `mid` (membership); refresh tokens belong to a session and rotate inside it.
  Logout ends that session only; password change or reset and disabling the account end all of them.

**Still to build:** invitations with hashed single-use tokens, verification,
reset, lockout and MFA (Phase 2).

## 5. Tenant provisioning (built in step 1.6)

`POST /api/platform/tenants` saves the tenant as `PROVISIONING` with a run in `platform.tenant_provisioning_runs`
(target status, first admin's name and email, never the password), then `TenantProvisioningService` runs the steps in
order, each in its own transaction with its completion recorded in `platform.tenant_provisioning_steps`:

1. `CREATE_SCHEMA`: schema `tenant_<id hex>` and every per-tenant changelog (`TenantSchemaApi`).
2. `CREATE_ADMIN_LOGIN`: the first TENANT_OWNER in auth (`UserAccountApi`); the new user id is stored on the run.
3. `CREATE_ADMIN_PROFILE`: their profile in the tenant schema (`TenantUserApi`, skips an existing one).
4. `ACTIVATE`: the target status (TRIAL), run SUCCEEDED, `TenantStatusChangedEvent` clears the access cache.

Every step is idempotent. A failing step stops the run: the tenant becomes `PROVISIONING_FAILED`, the run records the
step and a short error, and nothing is deleted. Only TRIAL and ACTIVE tenants can be used, and a tenant in a
provisioning state cannot be switched on by hand (only deactivated after a failure). A PLATFORM_ADMIN retries with
`POST /api/platform/tenants/{id}/provisioning/retry`, which resumes at the first unfinished step; before the login
exists the retry must carry the admin password and may replace the email. Two retries cannot run at once (optimistic
lock on the run; a run idle for 10 minutes counts as dead). The platform Tenants page shows the steps and the retry form.

Later (with the features they belong to): roles and permissions seeding, invitations instead of a typed password, the
trial subscription record, the activation email through the outbox, lifecycle states `DELETION_PENDING` / `DELETED`.

## 6. Authentication (built + target)

Built: `/auth/login`, `/auth/refresh` (rotation, status checks), `/auth/logout`, `/auth/change-password`.
Target: switch tenant, revoke sessions from a UI, lockout, rate limiting.

**Per-request access check (built, 1.4a):** every module's `JwtAuthFilter` delegates to
`common.security.AccessTokenVerifier`. It checks the signature and expiry, requires a `sid` claim, and asks auth through
`SessionAccessApi` whether that session still grants access: session open and unexpired, user ACTIVE, membership ACTIVE,
tenant ACTIVE or TRIAL. Anything unknown means no. Answers are cached for `auth.session-check.cache-seconds` (default 10)
in `SessionAccessCache`, which is cleared at once (and again after commit) by logout, password change or reset, user or
membership status changes, and `TenantStatusChangedEvent` from the platform module. So logout or suspension locks the
user out on their next request, not when the 15-minute token runs out. The cache is in process, which fits the single
app instance; more instances would need a shared cache or a broadcast.

**Configuration safety (built, 1.1):** `JwtSecretGuard` stops the app from starting in `preprod` or `prod` when
`JWT_SECRET` is missing, not Base64, shorter than 256 bits, or equal to the public development key in `application.yaml`.

## 7. Subscription lifecycle and billing (target, Phase 4)

Subscription states TRIAL, ACTIVE, PAST_DUE, GRACE_PERIOD, SUSPENDED, CANCELLED, EXPIRED, independent of tenant
state. Payments are **manual UPI** for now: the billing page shows a UPI QR for the invoice, the customer enters the
UTR, a platform admin confirms. The UPI ID is a platform setting. Implemented as `ManualUpiPaymentGateway` behind a
`PaymentGateway` interface so a gateway can be added later.

## 8. Notifications (target, Phase 5)

A `notification` module with provider-independent email, HTML + text templates, a transactional outbox with retry,
dead letter and delivery status. Today: invitation emails via `@Async` listener after commit (can be lost on restart).

## 9. Files (target, Phase 5)

`StorageProvider` interface with a Supabase Storage adapter: private buckets per environment, tenant id as path
prefix, signed download URLs, type and size checks, storage counted toward plan limits.

## 10. Security

Built: role checks on every endpoint (401/403), tenant filter from the JWT, per-module error handlers, secrets only
from environment variables, voice API keys referenced by env var name and never stored. Gaps and fixes are tracked
in the plan (§1.4) and the status document.

## 11. Deployment

Render: `Dockerfile` (JVM tuned for 512 MB) and `render.yaml` (API + static frontend). Guide: `docs/DEPLOY_RENDER.md`.

## 12. Operational procedures

To be written in Phase 7: tenant migration status and retry, provisioning retry, backup and restore (Neon branches),
incident and rollback steps.


## Roles and permissions (Phase 2.5)

- Login roles live in `common.model.UserRole`; permissions in `common.security.Permission`; the default mapping in
  `common.security.RolePermissions`. Every JWT filter turns the role into authorities: `ROLE_<role>` plus each permission.
- Endpoints are secured by permission. Tenant rules: `tenant/config/TenantEndpointPermissions`.
- The tenant module also resolves a user's custom role and data scope (`TenantAccessResolver`, cached 60 s, evicted on change).
  A custom role is stored in the tenant schema and only narrows its base role, so auth's coarser checks stay safe.
- Record scope (`DataScope` ALL / TEAM / OWN) is applied in services through `RecordAccess`; out-of-scope records are 404.

## Several organisations per account (Phase 2.6)

- `auth.users` is the person (one email, one password); `auth.tenant_memberships` holds a role and status per tenant.
  `users.tenant_id` / `users.role` point to the membership used last, which the next sign-in opens.
- A session belongs to one membership; tokens, refreshes and the per-request check use that membership's tenant and role.
- `POST /auth/switch-tenant` opens a session in another active membership and ends the current one.
- Tenant admins act on their own membership of a person only; platform staff act on the whole account.
