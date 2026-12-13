# HR CRM: Module Structure

The backend is a **modular monolith**: one Spring Boot application (`app`, port 8080) built from
plain Maven modules, the same layout as FundDash. There is no service registry, no gateway and no
HTTP between modules. The React/Vite frontend (`hr-frontend`) calls the app directly
(the dev server proxies `/auth` and `/api` to port 8080).

## Modules

| Module | Package | Owns | Schema |
|---|---|---|---|
| `common` | `com.fms.hr_crm.common` | Shared `UserRole` / `UserType`, the interfaces modules call each other through (`common.api`), `SchemaAwareLiquibaseFactory`, `SecurityChainOrder` | — |
| `auth` | `com.fms.hr_crm.auth` | Sign-in, JWT issuance, refresh tokens, users, welcome emails. URLs `/auth/**` | `auth` |
| `platform` | `com.fms.hr_crm.platform` | Tenants, subscriptions, licences, support tools, audit log. URLs `/api/platform/**` | `platform` |
| `tenant` | `com.fms.hr_crm.tenant` | The tenant CRM (users, teams, leads, clients, properties, deals, tasks...) and the AI Calling Centre. URLs `/api/tenant/**` | `tenant` |
| `lead` | `com.fms.hr_crm.lead` | Older recruitment leads and recruiters. URLs `/api/leads/**`, `/api/recruiters/**`, `/api/dashboard/**` | `lead` |
| `app` | `com.fms.hr_crm` | `HrCrmApplication` (the only `main`), all `application-*.yaml`, CORS, the fallback security chain, and every `@SpringBootTest` | — |

Dependency rule: a module depends on `common` (and, if ever needed, on modules listed before it in
the parent `pom.xml`), never on a later module and never on `app`. Only `app` knows every module.

## How modules talk to each other

Through Java interfaces in `common.api`, implemented by the owning module (dependency inversion), so
no module needs another module's jar on its compile path:

| Interface | Implemented by | Used by |
|---|---|---|
| `common.api.auth.UserAccountApi` | `auth.api.UserAccountApiAdapter` | platform (tenant admins, support reset/unlock), tenant (agent and viewer logins) |
| `common.api.platform.TenantDirectoryApi` | `platform.api.TenantDirectoryApiAdapter` | auth (block logins of suspended tenants), tenant (licence limits) |
| `common.api.tenant.TenantUserApi` | `tenant.api.TenantUserApiAdapter` | platform (tenant profile of the admins it provisions) |

The calls run in the same request and thread, so the signed-in user is the caller (auth applies the
same "who may create whom" rules as `/auth/register`). Feign is only used for outside APIs (Bolna).

## Per-module pieces

Each module keeps its own:

- **Schema and migrations**: `<Module>Schema.NAME`, used in every `@Table(schema = ...)`, and a
  `config/LiquibaseConfig` that runs `db/changelog/<module>/db.changelog-master.xml` in that schema.
- **Security chain**: `config/SecurityConfig` with a `securityMatcher` for the module's URLs and its
  own JWT filter and principal type. URLs no module claims fall through to the app's fallback chain
  (only `/actuator/**`, `/h2-console/**` and `/error` are open there).
- **Exception handler**: `@RestControllerAdvice(basePackages = "com.fms.hr_crm.<module>")`.

Class names may repeat across modules (`SecurityConfig`, `DashboardService`, `LeadRepository`...):
the app names beans and repositories by their fully qualified class name. JPA entity names must be
unique, so the lead module's `Lead` is `@Entity(name = "RecruitmentLead")`.

## Layout

```
fms-hr-crm/
├── pom.xml            (parent: module list, versions)
├── common/
├── auth/              src/main/java/com/fms/hr_crm/auth/...      src/main/resources/db/changelog/auth/
├── platform/          src/main/java/com/fms/hr_crm/platform/...  src/main/resources/db/changelog/platform/
├── tenant/            src/main/java/com/fms/hr_crm/tenant/...    src/main/resources/db/changelog/tenant/
├── lead/              src/main/java/com/fms/hr_crm/lead/...      src/main/resources/db/changelog/lead/
├── app/               src/main/java/com/fms/hr_crm/HrCrmApplication.java
│                      src/main/resources/application*.yaml
│                      src/test/java/... (integration tests, one package per module)
├── hr-frontend/       (React + Vite, independent build)
└── scripts/run/start.sh
```

## Build and run

```bash
sh ./mvnw clean package -DskipTests       # builds app/target/hr-crm.jar
sh scripts/run/start.sh h2                # or local | preprod | prod (see docs/ENVIRONMENTS.md)
sh ./mvnw test                            # unit tests in each module, integration tests in app
```

## Adding a module

1. Create `<name>/pom.xml` with parent `hr-crm-parent` and a dependency on `common`.
2. Add it to `<modules>` in the parent `pom.xml` (before `app`) and to the parent's
   `dependencyManagement`, then add it as a dependency of `app`.
3. Put code under `com.fms.hr_crm.<name>`, add `<Name>Schema`, `config/LiquibaseConfig`,
   `config/SecurityConfig` (with a new `SecurityChainOrder` value) and a scoped exception handler.
4. If another module needs it, add an interface under `common.api.<name>` and implement it in the module.
