# HR CRM — Feature Inventory

_Last reviewed: 2026-12-12, against `master` @ `45ca15b`. Everything below was checked in the code, and the key flows were run locally on the `local` (H2) profile._

This file lists what the code does **today**. Each feature is marked:

- ✅ **Working**: in the code, and checked locally or clearly wired end to end
- ⚠️ **Partial**: in the code, but with a gap or bug (described inline)
- 📄 **Docs only**: described in `CLAUDE.md` / `MODULE_STRUCTURE.md`, but there is no module or code for it

---

## 1. System at a glance

| Module | Port | Status | What it does |
|---|---|---|---|
| `hr-service-registry` | 8761 | ✅ | A small in-house service registry (register, heartbeat, look up). This is not Eureka |
| `hr-gateway` | 8080 | ✅ | Reactive reverse proxy. Validates the JWT (HS384) and forwards to services by path prefix |
| `hr-auth-service` | 8086 | ✅ | Login, JWT and refresh tokens, register, change/reset password, unlock |
| `hr-platform-service` | 8087 | ✅ | SaaS back office: tenants, status, subscriptions, licences, audit, support |
| `hr-tenant-service` | 8088 | ✅ | The CRM each tenant uses: leads, clients, properties, appointments, deals, tasks, notes, users, teams, settings |
| `hr-lead-service` | 8081 | ⚠️ | Recruitment leads and recruiters with a status pipeline. It does not read the JWT (see §6) |
| `hr-common` | — | ✅ | Shared Feign-style clients (auth, platform), shared `UserRole`/`UserType`, registry auto-config |
| `hr-frontend` | 5173 | ✅ | React 19 + Vite SPA, with separate menus for platform users and tenant users |
| `hr-calling-service` | 8083 | 📄 | Commented out in the parent `pom.xml`, and there is no source folder. The gateway routes and frontend pages for it exist |
| `hr-ai-service` | 8082 | 📄 | Docs only (Claude lead scoring, call summaries, resume parsing) |
| `hr-notification-service` / WhatsApp | 8084 | 📄 | Docs only |
| `hr-ops-service` | 8085 | 📄 | Docs only (employees, payslips, leave) |

> **Domain note:** `hr-tenant-service` is modelled as a **real-estate CRM** (properties with bedrooms and sq ft, deals with sale price and commission, viewing appointments). The **recruitment** model (candidates, recruiters, position required) lives in `hr-lead-service`, and the current UI does not use it.

---

## 2. Users, roles and login

### Roles actually in the code (`hr-common` `UserRole`)
`PLATFORM_ADMIN`, `PLATFORM_AGENT`, `PLATFORM_VIEWER`, `TENANT_ADMIN`, `TENANT_AGENT`, `TENANT_VIEWER`

> 📄 The roles listed in `CLAUDE.md` (`PLATFORM_OWNER`, `SUPPORT_ADMIN`, `RECRUITER`, `HR_LEAD`, `VIEWER`) are **not** the live enum. The old enum in `hr-auth-service/.../entity/UserRole.java` is fully commented out.

The tenant service maps its own roles `ADMIN / AGENT / VIEWER` to `TENANT_ADMIN / TENANT_AGENT / TENANT_VIEWER` when it provisions logins.

### Seeded dev users (`DataInitializer`, only when the users table is empty)
| Email | Password | Role |
|---|---|---|
| `owner@hrcrm.local` | `Owner123!` | PLATFORM_ADMIN |
| `admin@demo.local` | `Admin123!` | TENANT_ADMIN |
| `recruiter@demo.local` | `Admin123!` | TENANT_AGENT |

⚠️ The two seeded tenant users get a **random `tenantId`** that matches no tenant in platform-service, so their data is not linked to any real tenant. To test the CRM, create a tenant as the owner and log in as its admin.

### Auth features (`hr-auth-service`, `/auth/**`)
| Feature | Endpoint | Status |
|---|---|---|
| Login with email + password (the JSON field is `username`) → access token (15 min) + refresh token (7 days) | `POST /auth/login` | ✅ |
| JWT claims: `sub`(email), `userId`, `role`, `tenantId`, `userType` | — | ✅ |
| Blocks login for SUSPENDED or INACTIVE users | — | ✅ |
| Blocks tenant users when their tenant is SUSPENDED or INACTIVE (calls platform-service; lets the login through if platform-service is down) | — | ✅ |
| Refresh-token rotation (the old token is revoked) | `POST /auth/refresh` | ✅ |
| Logout (revokes the refresh token) | `POST /auth/logout` | ✅ |
| Validate a token | `GET /auth/validate?token=` | ✅ |
| Register a user (used service-to-service) | `POST /auth/register` | ✅ (⚠️ open to anyone, no auth) |
| Change own password (revokes all sessions, clears `mustChangePassword`) | `POST /auth/change-password` | ✅ API · ⚠️ there is no UI page |
| Admin reset password (sets `mustChangePassword`) | `POST /auth/admin/reset-password` | ✅ |
| Admin unlock user | `POST /auth/admin/unlock-user` | ✅ |
| H2 console (local profile) | `/h2-console` on 8086 | ✅ |

### Frontend auth
- ✅ Login page. The access token is kept in memory and the refresh token in `localStorage`. The session is restored on reload.
- ✅ Axios interceptor: on a 401 it refreshes once and retries, then sends the user to `/login`.
- ⚠️ When `mustChangePassword` is true, the app goes to `/change-password`, but that route does not exist, so it falls back to the dashboard. All seeded users have this flag.
- ⚠️ The Vite proxy forwards `/login` to the gateway, so a **hard reload on `/login` returns 401**. Open `http://localhost:5173/` instead.

---

## 3. Platform staff (userType = PLATFORM)

UI menu: **Dashboard · Tenants · Subscriptions · Audit Logs · Support**

| Feature | Backend endpoint (`/api/platform/...`) | UI | Status |
|---|---|---|---|
| Dashboard counters: total, active, trial, suspended and inactive tenants, total users, new this month | `GET /dashboard`, `GET /stats` | Platform Home | ✅ |
| List tenants, filter by status, search by name, paged | `GET /tenants?status&search&page&size` | Platform Home, Tenants | ✅ |
| View one tenant | `GET /tenants/{id}` | — | ✅ |
| **Create tenant** (name, plan, first admin's name, email and password). Saves the tenant as `TRIAL`, provisions the `TENANT_ADMIN` login in auth-service, and writes an audit entry | `POST /tenants` | "+ New Tenant" | ✅ checked |
| Edit tenant name and plan | `PUT /tenants/{id}` | Tenants | ✅ |
| Activate, suspend or deactivate a tenant (suspend sets `suspendedAt`) | `PUT /tenants/{id}/activate\|suspend\|deactivate` | Row actions | ✅ |
| Delete a tenant (only allowed when it is INACTIVE) | `DELETE /tenants/{id}` | Row action | ✅ |
| Add another tenant admin | `POST /tenants/{id}/admin` | — | ✅ API only |
| Plans: `STARTER`, `PROFESSIONAL`, `ENTERPRISE` | — | — | ✅ |
| List subscriptions | `GET /subscriptions` (paged) | Subscriptions | ⚠️ the UI expects a plain array but the API returns a page |
| Set plan and expiry date | `PUT /tenants/{id}/subscription` | Edit Plan | ✅ |
| Renew by N months / cancel | `PUT /tenants/{id}/subscription/renew?months=`, `/cancel` | Renew / Cancel buttons | ⚠️ the UI calls `POST /subscriptions/{id}/renew\|cancel`, which does not exist |
| Upgrade / downgrade (checks the direction) | `PUT /tenants/{id}/subscription/upgrade\|downgrade?plan=` | — | ✅ API only |
| Licence limits: max recruiters, max viewers, storage MB, resume upload limit | `PUT /tenants/{id}/license` | API client exists | ⚠️ limits are saved, but nothing enforces them (`validateRecruiterLimit` and `validateViewerLimit` are never called) |
| Audit log: every tenant, subscription, licence and support action, filtered by tenant and action, paged | `GET /audit` | Audit Logs | ✅ checked |
| Support: reset a user's password | `POST /reset-password` | Support | ⚠️ the UI calls `/support/reset-password` (wrong path) |
| Support: unlock a user | `POST /unlock-user` | Support | ⚠️ the UI calls `/support/unlock-user` (wrong path) |
| Internal tenant status check, used by auth-service at login | `GET /internal/tenants/{id}/status` | — | ✅ |

⚠️ **There is no role check** on platform endpoints. Any logged-in user, tenant users included, can call `/api/platform/**`. I checked this: a TENANT_ADMIN token could list all tenants.

---

## 4. Tenant users (userType = TENANT), `hr-tenant-service`

All data is scoped by the `tenantId` in the JWT, which follows the CLAUDE.md rule. The API is split into three areas: `/api/tenant/admin`, `/api/tenant/agent` and `/api/tenant/viewer`.

⚠️ **The role areas are not enforced.** Any tenant user can call any of the three areas. I checked this: an AGENT token could list the admin's users.

### 4.1 Tenant Admin (`TENANT_ADMIN`)
UI menu: Dashboard · Leads · Clients · Properties · Appointments · Deals · Tasks · **Admin:** Users · Teams · Settings

| Feature | Endpoint (`/api/tenant/admin/...`) | Status |
|---|---|---|
| Dashboard: leads, clients, properties, total, open and closed-won deals, users | `GET /dashboard` | ✅ |
| Users: list, view, create (also provisions the login in auth-service), update (name, role, status, team), delete | `/users`, `/users/{id}` | ✅ create checked. ⚠️ deleting a user does not remove or disable their login in auth-service |
| Teams: list, create, update, delete (name, description, lead agent) | `/teams`, `/teams/{id}` | ✅ |
| Assign a lead to an agent | `PATCH /leads/{id}/assign` | ✅ |
| Company settings: name, logo URL, timezone, currency, lead sources | `GET/PUT /settings` | ✅ |
| Office locations: list, add, delete (with an HQ flag) | `/settings/offices` | ✅ |

### 4.2 Agent (`TENANT_AGENT`)
UI menu: Dashboard · My Leads · My Clients · My Properties · Appointments · My Deals · My Tasks

| Feature | Endpoint (`/api/tenant/agent/...`) | Status |
|---|---|---|
| My leads: list (assigned to me), view, create (assigned to me), update | `/leads` | ⚠️ creating a lead **without a `status` returns 500** (`NULL not allowed for column STATUS`). It works when `status` is sent |
| Lead statuses: NEW → CONTACTED → QUALIFIED → PROPOSAL → NEGOTIATION → CLOSED_WON / CLOSED_LOST (any change is allowed) | — | ✅ |
| My clients: list, view, create (optionally linked to a lead) | `/clients` | ✅ checked |
| My properties: list, view, create, update (category RESIDENTIAL / COMMERCIAL / LAND / INDUSTRIAL; status AVAILABLE / SOLD / RENTED / UNDER_OFFER / OFF_MARKET; price, address, beds, baths, sq ft, owner) | `/properties` | ✅ |
| Appointments: list mine, schedule (client + property + time), set status COMPLETED / CANCELLED / NO_SHOW | `/appointments`, `PATCH /appointments/{id}/status` | ✅ |
| Deals: list mine, view, create (property + client + price + commission, all required), update status OPEN / UNDER_CONTRACT / CLOSED_WON / CLOSED_LOST (closing sets `closedAt`) | `/deals` | ✅ |
| Tasks: list mine, view, create (title, description, assignee, due date, optional linked record), update status TODO / IN_PROGRESS / DONE / CANCELLED | `/tasks` | ✅ checked |
| Notes on any record (entityType + entityId): list, add, delete | `/notes` | ✅ API · no dedicated UI |
| Dashboard | uses `/api/tenant/viewer/dashboard` | ✅ |

### 4.3 Viewer (`TENANT_VIEWER`)
Read-only API: dashboard, leads, clients, properties, appointments, deals, settings, offices (`/api/tenant/viewer/...`). ✅

⚠️ The frontend sidebar checks for `role === 'VIEWER'`, but the token carries `TENANT_VIEWER`, so **viewers get the agent menu**.

⚠️ There is a mismatch in `TenantUser` (the security principal): `isAgent()` / `isViewer()` check `RECRUITER` / `AGENT` / `VIEWER`, which are not the real role names. These helpers are not used yet.

---

## 5. Recruitment leads (`hr-lead-service`), present in the backend but not in the UI

This is the original recruitment-agency feature set. The gateway routes `/api/leads`, `/api/recruiters` and `/api/dashboard` here.

| Feature | Endpoint | Status |
|---|---|---|
| Candidate leads: name, phone, email, company, position required, source (REFERRAL / PORTAL / WALK_IN / COLD_CALL / SOCIAL_MEDIA / OTHER) | `POST/GET /api/leads`, `GET /api/leads/{id}` | ⚠️ see §6 |
| Duplicate check by phone or email within a tenant | — | ✅ in code |
| **Round-robin auto-assignment** to the active recruiter with the fewest leads | — | ✅ in code |
| Status pipeline with enforced transitions: NEW → CONTACTED → INTERESTED / NOT_INTERESTED → CONVERTED → CLOSED. Moving to CONTACTED stamps `lastContactedAt` | `POST /api/leads/{id}/transition` | ✅ in code. ⚠️ the `note` field is accepted but thrown away |
| Reassign the recruiter | `POST /api/leads/{id}/assign?recruiterId=` | ✅ in code |
| Soft delete (`deletedAt`) | `DELETE /api/leads/{id}` | ✅ in code |
| Pipeline counts by status | `GET /api/leads/pipeline/stats` | ✅ in code |
| Recruiter dashboard (pipeline + top 5 recruiters) | `GET /api/dashboard/stats` | ✅ runs |
| Recruiters: list (with count of leads assigned), onboard, deactivate, search by name | `/api/recruiters` | ✅ runs |
| Onboarding a recruiter also tries to create a login in calling-service | — | ⚠️ calling-service does not exist, so this fails quietly with a warning |
| CSV lead import (name, phone, email, company, position, source, recruiter_id), with per-row errors | `CsvImportService` | ⚠️ the service exists but **no endpoint exposes it** |
| AI score / label (HOT / WARM / COLD) fields | — | 📄 the fields exist, but no AI service fills them |
| Internal endpoints for calling-service: campaign queue, status update, recruiter's leads, lead phone (protected by the `X-Internal-Service` header) | `/api/leads/internal/**` | ✅ in code |
| Thymeleaf pages (`templates/dashboard.html`, `leads/`, `recruiters/`, `login.html`) | — | ⚠️ the templates exist, but no MVC controller serves them |

The frontend has `LeadsPage`, `LeadDetailPage`, `RecruitersPage`, `DashboardPage`, `CallsPage`, `CallDetailPage` and `CampaignsPage` with API clients, but **none of these pages are routed in `App.tsx`**, so they cannot be reached.

---

## 6. Known gaps and bugs found during this review

> **Status (branch `fix/review-bugs`):** all 11 items below are fixed, with unit and integration tests. Other fixes on that branch: tenant ids are now handled as UUID strings in the frontend; agent and viewer roles are checked by their real names (`TENANT_AGENT`, `TENANT_VIEWER`); new tasks default to the creator; the admin can see and assign every lead, client, deal and task; Clients, Deals, Appointments, Tasks, Teams and Users use dropdowns instead of typing ids; a wrong role now gets 403 instead of 401.
>
> **Still open:** deleting a tenant user does not disable their login; the lead-service status transition note is discarded; the CSV lead import has no endpoint.

1. **Maven build fails on a clean checkout.** `hr-auth-service/.../entity/UserRole.java` is fully commented out, and `DataInitializer` imports `entity.*`, so javac reports "file does not contain class UserRole". I deleted that empty file in a scratch copy to build for this review. The repository is unchanged. The fix is to delete the file.
2. **lead-service ignores the JWT.** It has no JWT filter, so `@AuthenticationPrincipal UserPrincipal` is always null. `/api/leads` therefore errors (403 through the gateway), while `/api/recruiters` and `/api/dashboard` fall back to a hard-coded tenant `00000000-...-0001`. All `/api/**` paths are also `permitAll()`.
3. Platform and tenant APIs have no role checks (§3, §4).
4. Frontend ↔ backend path mismatches: subscription renew/cancel, support reset/unlock, and the shape of the subscriptions list (§3).
5. Creating a tenant lead without a `status` returns 500. Lombok `@Builder` overrides the field default with null.
6. Licence limits are saved but never enforced.
7. The viewer sidebar role check is wrong (`VIEWER` instead of `TENANT_VIEWER`).
8. There is no `/change-password` page, although login sends users there.
9. A hard reload on `/login` returns 401 because of the Vite proxy rule.
10. `/auth/register` is public, so anyone can create a user with any role.
11. The first tenant admin (created by platform-service) gets a login but no `tenant_users` row, so that admin does not appear in their own Users list or in the dashboard user count.

---

## 7. Docs-only features (no code yet) 📄

- **AI service (8082):** Claude lead scoring, call summaries, resume parsing (WireMock tests are planned in CLAUDE.md)
- **Calling service (8083):** Twilio calls, number masking, campaigns, Twilio voice token. The frontend pages and gateway routes exist, the service does not
- **WhatsApp / notification service (8084):** Meta WhatsApp API
- **Ops service (8085):** employees, payslips, leave
- **Postgres per-service schemas in prod:** only lead-service and tenant-service have Postgres settings in `application.yaml`

---

## 8. Running it locally

```bash
./mvnw clean install -DskipTests        # currently fails, see §6.1
java -jar hr-service-registry/target/*.jar
java -jar hr-gateway/target/*.jar
java -jar hr-auth-service/target/*.jar     --spring.profiles.active=local
java -jar hr-platform-service/target/*.jar --spring.profiles.active=local
java -jar hr-tenant-service/target/*.jar   --spring.profiles.active=local
java -jar hr-lead-service/target/*.jar     --spring.profiles.active=local
cd hr-frontend && npm install && npm run dev
```

Open `http://localhost:5173/`. The `local` profile uses in-memory H2, so all data is lost on restart. `JWT_SECRET` has a dev default.
