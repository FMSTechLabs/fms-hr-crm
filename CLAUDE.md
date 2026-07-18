# HR CRM Project - Claude Settings

## Project Overview 
This is a Spring Boot microservices HR CRM system for recruitment agencies.
It uses Claude API for AI features (lead scoring, call summaries, resume parsing).

- Parent Maven project with 7 microservices
- Each service is independent, owns its own DB schema
- Services communicate via REST (no shared DB joins across services)
- All ports: gateway=8080, lead=8081, ai=8082, calling=8083, whatsapp=8084, ops=8085, auth=8086, platform=8087

## Non-negotiable conventions
- Java 17, Spring Boot 3.5.4 (confirmed from parent pom)
- Constructor injection ONLY — no @Autowired on fields, ever
- User @RequredArgConstructor
- All entities use Long id with @GeneratedValue(strategy = IDENTITY)
- Liquibase for DB migrations — changelogs in `src/main/resources/db/changelog/`
- Services use a manual `LiquibaseConfig.java` bean so auto-config backs off (`@ConditionalOnMissingBean`)
- Correct Spring Boot 3.x autoconfigure exclusion path prefix: `org.springframework.boot.autoconfigure.*`
- DTOs separate from entities — never return JPA entities from controllers
- Global exception handler in every service — no raw 500s to clients
- Every public service method needs a unit test
- add logger on every service class, log at INFO level for important events, DEBUG for details
- all inter service communication is via fiengt clients, no RestTemplate or WebClient calls directly in service classes
- Every Class will follow java SOLID principals.

## Architecture
- `hr-gateway/` — Reverse proxy, JWT pass-through (port 8080)
- `hr-lead-service/` — Lead CRUD, pipeline management (port 8081)
- `hr-ai-service/` — All Claude API integrations (port 8082)
- `hr-calling-service/` — Twilio integration, call masking (port 8083)
- `hr-notification-service/` — Meta WhatsApp API (port 8084)
- `hr-ops-service/` — Employees, payslips, leave (port 8085)
- `hr-auth-service/` — JWT issuance, refresh tokens, user management (port 8086)
- `hr-platform-service/` — Tenant management, platform stats, subscriptions (port 8087)

## Multi-tenancy model
- Two user types: `PLATFORM` (manage the SaaS) and `TENANT` (clients using the CRM)
- Platform users: `PLATFORM_OWNER`, `PLATFORM_ADMIN`, `SUPPORT_ADMIN` — tenantId is NULL
- Tenant users: `TENANT_ADMIN`, `RECRUITER`, `HR_LEAD`, `VIEWER` — tenantId is set
- JWT carries: `sub` (email), `userId`, `role`, `tenantId`, `userType`
- All tenant-scoped services filter data by `tenantId` extracted from JWT — never from request params
- `hr-platform-service` calls `hr-auth-service` via Feign to provision tenant admin users on tenant creation

## Database
- h2 for development, PostgreSQL for production
- PostgreSQL 16, each service has its own schema
- Naming: snake_case tables, e.g. `lead_pipeline`, `call_recordings`
- Migrations: Liquibase changelogs in `src/main/resources/db/changelog/changes/`
- Master changelog at `src/main/resources/db/changelog/db.changelog-master.xml` includes individual files
- Changelog files named `{NNN}-{description}.xml`, e.g. `001-create-users-table.xml`
- Never write raw SQL — use Spring Data JPA repositories

## Testing rules
- Every service endpoint needs an integration test using @SpringBootTest
- Mock the Claude API calls using WireMock in tests
- Run `./mvnw test` before asking me to review any PRs

## Environment variables
- `ANTHROPIC_API_KEY` — Claude API key (never hardcode, never log)
- `DB_URL`, `DB_USER`, `DB_PASS` — PostgreSQL connection
- `JWT_SECRET` — Base64-encoded 256-bit HMAC key, shared between auth-service and gateway
- `TWILIO_ACCOUNT_SID`, `TWILIO_AUTH_TOKEN` — calling service
- `WHATSAPP_TOKEN` — Meta WhatsApp API token
- `AUTH_SERVICE_URL` — auth-service base URL (default: http://localhost:8086)
- `PLATFORM_SERVICE_URL` — platform-service base URL (default: http://localhost:8087)

## What NOT to do
- Do not create new services without updating the parent pom.xml
- Do not use `@Autowired` field injection — use constructors
- Do not add dependencies without checking if they conflict with Spring BOM
- Do not call the Claude API synchronously in a web request thread — use async/reactive                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                       mn  