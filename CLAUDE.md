# HR CRM Project - Claude Settings

## Project Overview 
This is a Spring Boot HR CRM system for recruitment agencies, built as a **modular monolith**
(same layout as FundDash): one deployable app made of Maven modules. Details: `MODULE_STRUCTURE.md`.
It uses Claude API for AI features (lead scoring, call summaries, resume parsing).

- Parent Maven project: `common`, `auth`, `notification`, `platform`, `tenant`, `ai`, and `app` (the only Spring Boot main)
- One app, one port: 8080. No gateway, no service registry
- Each module owns its own DB schema and Liquibase changelog; no joins across module schemas
- Modules call each other in process through interfaces in `common.api`, never over HTTP

## Non-negotiable conventions
- Java 17, Spring Boot 3.5.4 (confirmed from parent pom)
- Constructor injection ONLY — no @Autowired on fields, ever
- User @RequredArgConstructor
- All entities use Long id with @GeneratedValue(strategy = IDENTITY)
- Liquibase for DB migrations — changelogs in `src/main/resources/db/changelog/`
- Each module has a manual `config/LiquibaseConfig.java` bean (named `<module>Liquibase`) so auto-config backs off (`@ConditionalOnMissingBean`)
- Correct Spring Boot 3.x autoconfigure exclusion path prefix: `org.springframework.boot.autoconfigure.*`
- DTOs separate from entities — never return JPA entities from controllers
- Global exception handler in every module, scoped with `@RestControllerAdvice(basePackages = "com.fms.hr_crm.<module>")` — no raw 500s to clients
- Every public service method needs a unit test
- add logger on every service class, log at INFO level for important events, DEBUG for details
- Calls between modules go through an interface in `common.api.<module>` implemented by the owning module (an `api/*Adapter` class); never depend on another module's classes directly
- Feign clients only for outside APIs (e.g. Bolna); no RestTemplate or WebClient calls directly in service classes
- Every Class will follow java SOLID principals.

## Architecture
- `app/` — `HrCrmApplication`, all `application-*.yaml`, CORS, fallback security chain, all `@SpringBootTest` tests (port 8080)
- `common/` — shared roles/user types, `common.api` module interfaces, Liquibase factory
- `auth/` — JWT issuance, refresh tokens, user management (`/auth/**`, schema `auth`)
- `notification/` — email outbox and sending (schema `notification`); other modules publish `common.event.EmailRequestedEvent`, never send mail themselves
- `platform/` — Tenant management, platform stats, subscriptions (`/api/platform/**`, schema `platform`)
- `tenant/` — Tenant CRM and AI Calling Centre (`/api/tenant/**`, schema `tenant`)
- `ai/` — the only code that calls the Claude API (`ClaudeApiClient`, official Anthropic Java SDK); exposes `common.api.ai.LeadInsightApi`; no schema
- Planned, no code yet: calling (Twilio), WhatsApp, ops. Add them as modules, not services
- Each module owns a security chain for its URL prefix (`SecurityChainOrder`); unclaimed URLs get 401

## Multi-tenancy model
- Two user types: `PLATFORM` (manage the SaaS) and `TENANT` (clients using the CRM)
- Platform users: `PLATFORM_ADMIN`, `PLATFORM_SUPPORT`, `PLATFORM_FINANCE`, `PLATFORM_VIEWER` — tenantId is NULL
- Tenant users: `TENANT_OWNER`, `TENANT_ADMIN`, `SALES_MANAGER`, `SALES_AGENT`, `FINANCE_USER`, `TENANT_VIEWER` — tenantId is set
- Endpoints check permissions (`common.security.Permission`), not roles; see `docs/SAAS_ARCHITECTURE.md`
- JWT carries: `sub` (email), `userId`, `role`, `tenantId`, `userType`
- All tenant-scoped modules filter data by `tenantId` extracted from JWT — never from request params
- `platform` calls `auth` through `UserAccountApi` to provision tenant admin users on tenant creation, and `tenant` through `TenantUserApi` for their tenant profile

## Database
- h2 for development, PostgreSQL for production
- PostgreSQL 16 (Neon), one database. Shared module schemas `auth`, `platform`, `tenant` (entities use `@Table(schema = <Module>Schema.NAME)`); tenant data lives in one schema per tenant, `tenant_<id hex>`, with entities that name no schema. See `docs/SAAS_ARCHITECTURE.md` §3
- Naming: snake_case tables, e.g. `lead_pipeline`, `call_recordings`
- Migrations: Liquibase changelogs in `<module>/src/main/resources/db/changelog/<module>/changes/`
- Master changelog at `<module>/src/main/resources/db/changelog/<module>/db.changelog-master.xml` includes individual files
- Changelog files named `{NNN}-{description}.xml`, e.g. `001-create-users-table.xml`
- Never write raw SQL — use Spring Data JPA repositories

## Testing rules
- Every endpoint needs an integration test using @SpringBootTest; these live in `app/src/test/java` (same package as the module code). Unit tests stay in the module
- Mock the Claude API calls using WireMock in tests
- Run `./mvnw test` before asking me to review any PRs

## Environment variables
- `ANTHROPIC_API_KEY` — Claude API key (never hardcode, never log)
- Rule: only secrets are environment variables; URLs, flags and other plain settings live in `application-<profile>.yaml`
- `DB_PASS` — PostgreSQL password (URL and user are `spring.datasource.*` in the profile file)
- `JWT_SECRET` — Base64-encoded 256-bit HMAC key; `auth` signs with it, every module verifies
- `TWILIO_ACCOUNT_SID`, `TWILIO_AUTH_TOKEN` — calling service
- `WHATSAPP_TOKEN` — Meta WhatsApp API token
- `MAIL_USERNAME`, `MAIL_PASSWORD`, `BOOTSTRAP_ADMIN_PASSWORD`, `VOICE_*_SECRET`, `VOICE_*_API_KEY` — see `.env.local.example` and `docs/ENVIRONMENTS.md`

## What NOT to do
- Do not create new services or a second Spring Boot app: add a module, and update the parent pom.xml and `app/pom.xml`
- Do not use `@Autowired` field injection — use constructors
- Do not add dependencies without checking if they conflict with Spring BOM
- Do not call the Claude API synchronously in a web request thread — use async/reactive                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                       mn  