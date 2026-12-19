# HR CRM: what the product does

_Rewritten 2026-12-19 at the end of the SaaS build (phases 1 to 7, branch `feature/saas-phase7`). The step-by-step
history with the tests behind each line is in `SAAS_IMPLEMENTATION_STATUS.md`; the test numbers in `TEST_REPORT.md`._

HR CRM is a multi-tenant SaaS CRM for real estate agencies (India first, Singapore next), with an AI calling centre.
One Spring Boot app (modular monolith) and a React web app.

## 1. Modules

| Module | What it owns |
|---|---|
| `app` | The Spring Boot main, configuration per environment, CORS, fallback security, probes, metrics, API docs, all `@SpringBootTest` tests |
| `common` | Roles and permissions, the interfaces modules call each other through (`common.api`), tenant context, Liquibase factory, observability helpers |
| `auth` | Accounts, sign-in, sessions, invitations, password reset, memberships in several agencies (`/auth/**`) |
| `platform` | Our back office: agencies, provisioning, plans, subscriptions, invoices, UPI payments, usage, support (`/api/platform/**`, `/api/public/**`) |
| `tenant` | The agency CRM and the AI calling centre (`/api/tenant/**`), one database schema per agency |
| `notification` | Email outbox with retries, in-app notifications and preferences (`/api/notifications/**`) |
| `ai` | The only code that calls Claude (lead scoring) |
| `hr-frontend` | Public website, platform screens and agency screens |

Not built: WhatsApp, Twilio calling, HR operations (payroll, leave). They are planned as modules.

## 2. Public website and sign-up

- Landing, features and pricing pages (plans and prices come from the database), terms and privacy (draft wording).
- Self sign-up: company, country, currency, time zone, plan; 14-day trial; activation email; the agency's schema and
  defaults are created by a recorded, retryable provisioning run. Bots are filtered (honeypot, rate limit).

## 3. Accounts and security

- Invitations instead of typed passwords; accept page sets the password. Forgot and reset password, email
  verification, password rules and history.
- Sessions per device, list and end them, login history, lockout after 5 wrong passwords, rate limits.
- One person can work for several agencies and switch between them.
- Roles: platform admin, support, finance, viewer; agency owner, admin, sales manager, sales agent, finance, viewer.
  Every endpoint checks a permission; agents see their own records, managers their team, others all.
  Agencies can make custom roles that narrow a built-in role.
- Access is re-checked on every request (session, account, membership, agency status), so removal works at once.

## 4. Agency CRM

- Leads, clients, properties, appointments (calendar), deals with commission, tasks, notes, teams, offices.
- Lead CSV import with preview, export, bulk assign, duplicate detection and merge.
- Record pages with an activity timeline and documents (local folder or Supabase storage, plan storage limit).
- Reminders for appointments and due tasks; in-app and email notifications with per-person preferences.
- Reports: pipeline, sources and conversion, deals and commission per agent, agent activity, AI call results;
  download as CSV or Excel.
- Account page: subscription and usage, notification settings, requests to our team, audit history.

## 5. AI calling centre

- Providers per agency: built-in sandbox and Bolna (built from Bolna's docs; never run against a live account).
  Live calls stay off until `voice.live-calls-authorized` is set and the agency's provider is configured.
- One-off AI calls from a lead, and campaigns: preview, calling hours, concurrency, retries, pause, resume, stop.
- Call results update the lead: interest level, contacted, follow-up task, notice to the agent, do-not-call on opt-out.
- Compliance: do-not-call list, calling hours and days in the agency's time zone, transcript permission, retention.
- Dashboard: calls, answer rate, talk minutes, outcomes, per agent and per day; call history with filters.
- AI lead scoring (Claude): score 0 to 100, reason, suggested next step and follow-up date, turned into a task in one
  click; rescored after each answered call. Off until `app.ai.enabled` and `ANTHROPIC_API_KEY` are set; no name,
  phone number or email is sent.

## 6. Billing (our side)

- Plans as data with prices, trial days, limits and features; limits enforced on the server (users, seats, teams,
  custom roles, AI calling minutes and calls, storage).
- Subscriptions with trial, active, past due, grace, suspended, cancelled, expired; suspended and expired agencies
  are read-only.
- Invoices with GST by country, PDF; manual UPI payment with UTR verification by our finance staff; daily billing run.
- Usage snapshots per agency per day.

## 7. Platform back office

Dashboard, agencies (create, status, provisioning steps and retry), subscriptions, plans, payments to verify,
billing settings and tax rules, customer requests, support tools, email delivery (send a failed email again), audit.

## 8. Running in production

Health probes, graceful shutdown, security headers, JSON logs with request ids, business metrics behind a token,
error reporting hook, OpenAPI docs (off in prod). See `RUNBOOK.md`, and `COMPLIANCE.md` for telemarketing and data
protection controls and what still needs legal review.

## 9. Waiting on vinay

- Bolna API key and go-ahead for a live test call.
- Supabase project URL, bucket and service key per environment (until then documents use the local folder).
- Sender email address and SMTP login per environment.
- Final plan prices, seller name, address and GSTIN (Billing settings screen), `VITE_SALES_EMAIL`.
- Anthropic API key, if AI scoring should be on.
- Lawyer review of terms, privacy and `COMPLIANCE.md`.

## 10. Running it locally

```bash
sh ./mvnw clean package -DskipTests
cp .env.local.example .env.local         # fill in the Neon dev branch details
sh scripts/run/start.sh local            # or: preprod | prod | h2 (in-memory, no env file)
```

Open `http://localhost:5173/`. Demo logins on `local` and `h2`: admin@demo.local / Admin123!.
API docs: `http://localhost:8080/swagger-ui.html`. Environments: `ENVIRONMENTS.md`.
