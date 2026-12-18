# SaaS implementation status

_Statuses: NOT_STARTED · IN_PROGRESS · IMPLEMENTED · TESTED · BLOCKED. A row is TESTED only when the "Evidence"
column names a passing test. Section numbers refer to `docs/saas/SAAS_REQUIREMENTS.md`; steps to `DEVELOPMENT_PLAN.md`._

Last updated: 2026-12-18 (Phase 2, step 2.4). Full run: see the step 2.1 commit (`./mvnw verify`).

## Phase 1 – Multi-tenant foundation

| Step | Requirement | Status | Evidence / notes |
|---|---|---|---|
| 1.1 | Deleting a tenant user disables their login (§4.5 defect) | TESTED | `TenantUserLoginLifecycleIntegrationTest.deletedUserCanNeitherLogInNorRefresh`, `UserManagementServiceTest.deleteUser*`, `AuthServiceUserStatusTest` |
| 1.1 | Suspending a tenant user blocks login; reactivating restores it | TESTED | `TenantUserLoginLifecycleIntegrationTest.suspendedUserIsBlockedAndReactivatedUserGetsBackIn` |
| 1.1 | Tenant admins can't change platform users or other tenants' users (§4.2) | TESTED | `AuthServiceUserStatusTest.tenantAdminMayNot*` |
| 1.1 | Refresh refused for inactive/suspended users and tenants (§5) | TESTED | `AuthServiceUserStatusTest.refreshIsRefusedForAnInactiveUserAndTheTokenStaysRevoked` |
| 1.1 | No public/weak JWT key in preprod or prod (§16 secrets) | TESTED | `JwtSecretGuardTest` |
| 1.1 | `docs/SAAS_ARCHITECTURE.md`, this status file | IMPLEMENTED | |
| 1.1b | CI on every PR: backend verify, frontend lint + type check + build, Docker build | BLOCKED | Written as `scripts/ci/github-ci-workflow.yml`; must be copied to `.github/workflows/ci.yml` by someone whose GitHub token has the `workflow` scope |
| 1.1b | Coverage floor (66% lines, measured 68.1%) | TESTED | `scripts/ci/check-coverage.py` on the merged JaCoCo report |
| 1.1b | Architecture rules: modules isolated, no field injection, no RestTemplate/WebClient, controllers never return entities | TESTED | `ModuleArchitectureTest` (6 tests) |
| 1.1b | Dependency vulnerabilities | IMPLEMENTED | Dependabot weekly (Maven, npm, Docker, Actions) + `npm audit --audit-level=high` in CI; fixed 3 high npm advisories (axios, follow-redirects, react-router) with `npm audit fix` |
| 1.2 | Integration tests on real PostgreSQL 16 (Testcontainers; needs Docker locally and in CI) | TESTED | `PostgresStartupIntegrationTest`: all module schemas created by Liquibase, entities validated (`ddl-auto: validate`), login and tenant list work. Reuse with `@Import(PostgresTestContainer.class)` + `@ActiveProfiles("pgtest")` |
| 1.3 | Identity fields: normalized email (unique, case-insensitive login), email verified flag, last login, password changed date (§4.1) | TESTED | `SessionLifecycleIntegrationTest.emailIsMatchedWithoutCaseOrSpaces`; auth changelog 003 |
| 1.3 | Tenant memberships in `auth.tenant_memberships`, unique per user and tenant, status INVITED/ACTIVE/SUSPENDED/DEACTIVATED, kept in step with tenant admin actions (§4.1, §4.5) | TESTED | `MembershipServiceTest`, `AuthServiceUserStatusTest`, `SessionLifecycleIntegrationTest.loginOpensASession…`; changelog 004; back-fill `IdentityBackfill` |
| 1.3 | Login sessions: one per device, IP and user agent, token carries `sid` and `mid`; refresh rotates inside the session (§5) | TESTED | `SessionServiceTest`, `SessionLifecycleIntegrationTest.refreshKeepsTheSameSession`; changelog 005 |
| 1.3 | Logout ends only that device; password change or reset and account disable end every session (§4.4, §5) | TESTED | `SessionLifecycleIntegrationTest.logoutEndsOnlyThatDevicesSession`, `.changingThePasswordEndsEverySession` |
| 1.4b | Tenant context from the verified token only (`TenantContextFilter`, `TenantContext`, `TenantExecutor` for background work) (§3.2) | TESTED | `TenantContextTest`, `TenantContextFilterTest` (header/param tenant ids ignored), `AccessTokenVerifierTest` |
| 1.4b | Hibernate schema-per-tenant on the shared pool: tenant schema on borrow, empty `no_tenant` schema on release, schema names validated (§3.2) | TESTED | `SchemaPerTenantConnectionProviderTest`, `SchemaPerTenantIntegrationTest` (Postgres: own schema per tenant, reused connections fall back to `no_tenant`) |
| 1.4b | Each new tenant gets its own schema `tenant_<id hex>` | TESTED | `TenantSchemaServiceTest`, `TenantServiceCreateTest` |
| 1.4a | Immediate revocation: every request checks the token's session, the user, the membership and the tenant (ACTIVE or TRIAL), in one shared `AccessTokenVerifier` used by all four modules; a 10-second cache is cleared by every logout, password change, status change and tenant suspension; tokens without a session are refused (§5) | TESTED | `AccessTokenVerifierTest`, `SessionAccessServiceTest`, `SessionAccessCacheTest`, `SessionLifecycleIntegrationTest.logoutLocksTheAccessTokenOutAtOnce`, `.suspendingTheTenantLocksSignedInUsersOutAtOnce` |
| 1.4a | Demo tenant: local and test runs seed a real active "Demo Agency" tenant with admin@demo.local and recruiter@demo.local (they used to point at tenants that didn't exist) | TESTED | `DemoTenantSeederTest`, `AuthSecurityIntegrationTest` |
| 1.5 | Tenant entities have no fixed schema; the tenant changelog runs in each tenant's schema when the tenant is created (`TenantSchemaApi`) and for every tenant at start-up; Liquibase's lock and history tables live in each tenant schema, one failing tenant does not stop the others (§3.4) | TESTED | `TenantSchemaStartupMigratorTest`, `SchemaPerTenantIntegrationTest.aNewTenantsSchemaHasAllTenantTables`, `.aTenantsDataIsWrittenToItsOwnSchemaOnly` (Postgres, `ddl-auto: validate` against the reference schema) |
| 1.5 | Module calls into the tenant module run as that tenant in a new transaction (`TenantUserApiAdapter`) | TESTED | `TenantUserApiAdapterTest`, every test that creates a tenant through the platform API |
| 1.5 | Voice worker runs each ACTIVE/TRIAL tenant's due jobs inside that tenant; webhooks arrive on a random route key (`tenant.voice_webhook_routes`) that names the tenant and configuration, the config id no longer works as an address | TESTED | `VoiceJobWorkerTest`, `VoiceWebhookRouteServiceTest`, `VoiceCallFlowIntegrationTest` |
| 1.5 | Older `lead` recruitment module (`/api/leads`, `/api/recruiters`, `/api/dashboard`) and its unrouted frontend pages removed (vinay, 2026-12-18); modules register per-tenant changelogs as `TenantChangelog` beans | DONE | `ModuleArchitectureTest`; old `lead` schema dropped in 1.7 |
| 1.6 | Tenant provisioning is a recorded state machine (`TenantProvisioningService`): tenant `PROVISIONING` → steps CREATE_SCHEMA, CREATE_ADMIN_LOGIN, CREATE_ADMIN_PROFILE, ACTIVATE, each in its own transaction with its completion recorded in `platform.tenant_provisioning_steps` → target status (TRIAL); a failure sets `PROVISIONING_FAILED` with the step and a short error, nothing is deleted | TESTED | `TenantProvisioningServiceTest`, `TenantProvisioningStepsTest`, `TenantProvisioningIntegrationTest` |
| 1.6 | Retry: `POST /api/platform/tenants/{id}/provisioning/retry` (PLATFORM_ADMIN) resumes at the first unfinished step; the admin password is never stored, so a retry before the login exists must send it (and may replace a rejected email); concurrent retries rejected (optimistic lock, a run idle 10 min counts as dead); status `GET …/provisioning`; Tenants page shows the steps and a Retry form | TESTED | `TenantProvisioningIntegrationTest`, `TenantValidatorStatusTest` (no manual status change while provisioning) |
| 1.6 | Not yet: roles/permissions seeding, invitation instead of a typed password, trial subscription record, activation email via outbox, Postgres advisory lock (Liquibase's per-schema lock table covers concurrent migrations today) | NOT_STARTED | Phases 2–3, with the features they belong to |
| 1.7 | Shared tenant tables retired: Hibernate validates against a new, always-empty reference schema `tenant_template`; the old tables in schema `tenant` are no longer migrated, read or written | TESTED | `PostgresStartupIntegrationTest`, `SchemaPerTenantIntegrationTest` (reference copy stays empty) |
| 1.7 | Demo tenant re-seeded: on a database seeded before 1.5, `DemoTenantSeeder` puts the demo users' profiles into the demo tenant's own schema (idempotent; local and h2 only). New `UserAccountApi.findUserIdByEmail` | TESTED | `DemoTenantSeederTest`, `UserAccountApiAdapterTest` |
| 1.7 | Tenants created before 1.6 get a completed provisioning record at start-up (`ProvisioningRecordBackfill`) | TESTED | `TenantProvisioningServiceTest`, `ProvisioningRecordBackfillTest` |
| 1.7 | Retired tables in schema `tenant` and the old `lead` schema dropped by `shared/002-drop-retired-tables.xml` on databases that still have them (vinay approved 2026-12-18: no data) | TESTED | `RetiredTablesDropIntegrationTest` (Postgres) |
| 1.8 | Isolation suite, all 13 multi-tenancy cases of §21, on Postgres with two provisioned tenants and a connection pool of 2: own records visible; other tenant's leads, clients, properties, deals, tasks, notes, teams, offices and voice providers cannot be read, updated or deleted; tenant id or schema name in query, header or body ignored; 40 concurrent requests never mix; reused connections never keep a tenant schema and no-tenant work cannot reach tenant tables; background work runs in the right tenant; tenant suspension and membership deactivation block the next request; a user with memberships in two tenants only reaches the one of their session | TESTED | `TenantIsolationIntegrationTest` |
| 1.8 | Records missing from the current tenant (including other tenants' ids) answer 404 instead of 400 (`ResourceNotFoundException`) | TESTED | `TenantIsolationIntegrationTest` |
| 1.8 | Note: the session's tenant comes from the user's home tenant; choosing between memberships (switch tenant) is Phase 2 | NOT_STARTED | |

## Phase 2 – User lifecycle and sessions

| Step | Requirement | Status | Evidence / notes |
|---|---|---|---|
| 2.1 | Invitations replace temporary passwords (§4.3, D4): admin enters email and role; login created as INVITED (cannot sign in), pending membership, 256-bit random token, only its SHA-256 hash stored, 48 h expiry (`app.invitations.expiry`) | TESTED | `InvitationServiceTest`, `InvitationTokensTest`, `InvitationFlowIntegrationTest.anInvitedUserActivatesTheirAccountFromTheLink` |
| 2.1 | Accept: token checked, user sets password, email marked verified, terms accepted (`terms_accepted_at`), login and membership ACTIVE, tenant profile ACTIVE, token used up, activation email | TESTED | `InvitationFlowIntegrationTest`, `InvitationAcceptedListenerTest`, `InvitationEmailComposerTest` |
| 2.1 | Single use; expired, replaced and withdrawn links answer 410 with a clear message; two accepts at once: one wins (optimistic lock, 409) | TESTED | `InvitationFlowIntegrationTest`, `InvitationServiceTest` |
| 2.1 | Resend (new link, old one dead, cooldown and send limit), revoke (pending user removed, address free again), duplicate invitation refused (409) | TESTED | `InvitationFlowIntegrationTest`, `UserManagementServiceTest` |
| 2.1 | Licence check at invite time (pending invitations count) and permission check on the backend: tenant admins only invite tenant roles into their own tenant | TESTED | `UserManagementServiceTest.createUserStopsWhenLicenceLimitReached`, `AuthServiceRegisterTest`, `InvitationFlowIntegrationTest.anotherTenantsAdminCannotResendOrRevoke` |
| 2.1 | First tenant admin (tenant creation) and extra tenant admins (platform) are invited; no password field anywhere; temporary-password email removed | TESTED | `TenantProvisioningIntegrationTest`, `InvitationFlowIntegrationTest.aPlatformAdminInvitesAnotherTenantAdmin`, `TenantProvisioningStepsTest` |
| 2.1 | Web app: accept-invitation page (token kept after `#`, sent only in a request body), Invite User form, Invited status with Resend and Withdraw, no password fields in tenant creation | IMPLEMENTED | lint and production build pass; not clicked through in a browser |
| 2.1 | Audit: invitations logged (who, whom, tenant); stored audit trail for tenant-side actions comes with the notification/audit work | IMPLEMENTED | log lines in `InvitationService` |
| 2.1 | Rate limiting of the public accept/preview endpoints | NOT_STARTED | Phase 2.4 (Bucket4j); tokens are 256-bit so guessing is not practical |
| 2.2 | Forgot password: same 202 answer whether or not the address has an account (no enumeration); link only for ACTIVE accounts; at most 3 per hour | TESTED | `PasswordRecoveryIntegrationTest.forgotPasswordAnswersTheSameForUnknownAddresses`, `.forgotPasswordIsLimitedPerHour`, `AccountRecoveryServiceTest` |
| 2.2 | Reset through email: single-use, 1 h link (hash stored), all other reset links used up, every session ended, "password changed" email | TESTED | `PasswordRecoveryIntegrationTest.aForgottenPasswordIsResetFromTheEmailedLink`, `AccountTokenServiceTest` |
| 2.2 | Password strength (8–128, letter and digit, not common, not the email) and history (current + last 5 refused) on accept, reset, change and support reset | TESTED | `PasswordPolicyTest`, `PasswordServiceTest`, `PasswordRecoveryIntegrationTest` |
| 2.2 | Change password: checks current password, applies rules, ends every session (the web app signs in again), notifies by email | TESTED | `PasswordRecoveryIntegrationTest.changingThePasswordChecksTheRulesAndEndsSessions`, `PasswordChangeServiceTest` |
| 2.2 | Email verification: signed-in user asks for a link (24 h, 3 per hour), link confirms the address; invitation acceptance and password reset also confirm it; `emailVerified` in the login response and a banner in the web app | TESTED | `PasswordRecoveryIntegrationTest.anEmailAddressIsVerifiedFromTheLink` |
| 2.2 | Web app: forgot-password, reset-password and confirm-email pages | IMPLEMENTED | build passes; not clicked through in a browser |
| 2.3 | Login states INVITED, PENDING_VERIFICATION, ACTIVE, LOCKED, SUSPENDED, DEACTIVATED, DELETED with defined meanings (Javadoc of auth `UserStatus`); only ACTIVE signs in, each other state gets its own message; INACTIVE renamed DEACTIVATED (data migrated in auth 008 and tenant 015) | TESTED | `AuthServiceUserStatusTest`, `TenantUserLoginLifecycleIntegrationTest.deactivatedUserIsBlockedUntilReactivated` |
| 2.3 | Soft delete: login anonymised (`deleted-<id>@deleted.invalid`, unusable password, `deleted_at`), membership ended, every session ended; tenant profile kept as DELETED and anonymised so records keep their link; hidden from lists, lookups, licence counts and the dashboard; the address can be invited again | TESTED | `TenantUserLoginLifecycleIntegrationTest.deletedUserIsHiddenAndTheAddressCanBeInvitedAgain`, `UserManagementServiceTest` |
| 2.3 | Last-admin protection: the only active admin of a tenant cannot be deleted, demoted, suspended or deactivated (409) | TESTED | `TenantUserLoginLifecycleIntegrationTest.theOnlyActiveAdminCannotBeRemoved`; becomes "last owner" with the TENANT_OWNER role in 2.5 |
| 2.3 | PENDING_VERIFICATION and LOCKED are defined and refused at sign-in but nothing sets them yet | PARTIAL | public sign-up is not in scope; LOCKED will be set by platform support (2.4 adds timed lockout after failed sign-ins) |
| 2.4 | D2: refresh tokens are random 256-bit values stored only as SHA-256 (`token_hash`); old plain-text tokens were removed by auth 009, so everyone signs in once after the upgrade | TESTED | `SessionSecurityIntegrationTest.refreshTokensAreStoredHashedAndRotate`, `RefreshTokenServiceTest` |
| 2.4 | Stolen refresh token: a replaced token that comes back later than `auth.refresh-token.reuse-grace` (30 s) ends the whole session; within the grace (a second tab) it is only refused. The web app shares one refresh between parallel calls and picks up a token another tab swapped | TESTED | `SessionSecurityIntegrationTest.aStolenRefreshTokenEndsTheSession` |
| 2.4 | My sessions: `GET /auth/sessions`, `DELETE /auth/sessions/{id}` (own only, else 404), `POST /auth/sessions/revoke-others`, `POST /auth/logout-all` | TESTED | `SessionSecurityIntegrationTest.usersSeeAndEndTheirOwnSessions`, `SessionServiceTest` |
| 2.4 | Login history: every attempt (success, wrong password, unknown email, locked out, account or organisation blocked) with address and browser; `GET /auth/login-history` shows the latest 20 | TESTED | `SessionSecurityIntegrationTest.repeatedWrongPasswordsLockTheAccountForAWhile`, `LoginAttemptServiceTest` |
| 2.4 | Lockout: 5 wrong passwords in a row lock sign-in for 15 min (429 with the wait); support's unlock ends it early. Account status is now only revealed after a correct password | TESTED | same test; `InvitationFlowIntegrationTest` now expects 401 for an invited user |
| 2.4 | D7: Bucket4j rate limits per client address on login, refresh, forgot password, send verification, reset, verify and invitation preview/accept (429 + `Retry-After`), in memory for one instance; off in the h2/test profiles | TESTED | `AuthRateLimitIntegrationTest`, `AuthRateLimitFilterTest` |
| 2.4 | Sessions, history and security pages in the web app | NOT_STARTED | step 2.7 |

## Later phases

| Phase | Area | Status |
|---|---|---|
| 2 | Verification, password reset, lockout, sessions, roles and permissions (2.2–2.7) | NOT_STARTED |
| 3 | Public registration, onboarding, customer account area | NOT_STARTED |
| 4 | Plans as data, subscription states, manual UPI payments, invoices, usage metering | NOT_STARTED |
| 5 | Notification module and outbox, CRM enhancements, Supabase file storage | NOT_STARTED |
| 6 | AI Calling Centre phases 3–5 and compliance | NOT_STARTED |
| 7 | Production hardening, OpenAPI, monitoring, backups | NOT_STARTED |

## Known gaps still open

- Refresh tokens are stored in plain text (Phase 2.4).
- No login rate limiting or lockout (Phase 2.4).
