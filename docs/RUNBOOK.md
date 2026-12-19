# Runbook: running HR CRM in production

For the people who keep the app running. Deploy steps are in `DEPLOY_RENDER.md`, settings in `ENVIRONMENTS.md`.

## 1. Is it up?

| Check | URL | Meaning |
|---|---|---|
| Liveness | `GET /actuator/health/liveness` | the JVM is running; restart it if this fails |
| Readiness | `GET /actuator/health/readiness` | it can take traffic; DOWN while the database is unreachable. Render's health check uses this |
| Overall | `GET /actuator/health` | status only, no details |

A deploy or restart drains first (`server.shutdown: graceful`, 25 s per phase): running requests finish, scheduled jobs
finish their current item, the AI scoring pool gets 10 s. Work that did not start stays queued in the database
(outbox emails, voice jobs, campaign entries, QUEUED lead scores) and is picked up after the restart.

## 2. Logs

- preprod and prod write one JSON object per line (Elastic Common Schema); local runs write plain text.
- Every web request has an id: response header `X-Request-Id`, field `requestId` in each log line of that request,
  and quoted in every 500 answer as "reference …". When a user reports an error, ask for that reference and search
  the logs for it.
- Never logged: passwords, tokens, API keys, AI prompts and answers, file contents.

## 3. Metrics and alerts

`GET /actuator/prometheus` with `Authorization: Bearer <METRICS_TOKEN>` (set the token in the host's environment;
without it nobody can read metrics). Business counters (names in `common/observability/MetricNames`):

| Metric (Prometheus name) | Tags | Alert idea |
|---|---|---|
| `hrcrm_errors_unexpected_total` | module, type | any increase over 5 min |
| `hrcrm_tenants_provisioning_total` | result, step | `result="failed"` > 0: retry from the platform Tenants page |
| `hrcrm_signups_total` | result (created, repeat, spam) | spam spike = bot traffic |
| `hrcrm_emails_total` | result (queued, sent, retry, dead) | `dead` > 0: check SMTP login; platform staff re-queue with `POST /api/platform/notifications/emails/{id}/retry` |
| `hrcrm_payments_total` | event (reported, confirmed, rejected, refunded) | reported but not confirmed for a day: verify UTRs |
| `hrcrm_voice_calls_finished_total` | status, outcome | share of FAILED above normal: provider problem |
| `hrcrm_ai_requests_total`, `hrcrm_ai_tokens_total` | feature, result / kind | errors > 0; tokens show the Claude bill |

Plus the standard JVM, HTTP (`http_server_requests_seconds`), Hikari pool and Tomcat metrics.

Error tracking: unexpected errors go through `common.observability.ErrorReporter`. The default counts them (above).
To send them to Sentry or similar, add its SDK and a bean implementing `ErrorReporter`; the default steps aside.

## 4. Database backups and restore (Neon)

Neon keeps a history of every change and can restore a branch to any moment inside the history window:
6 hours on the Free plan, 1 day by default and up to 7 days on Launch, up to 30 days on Scale (check the project's
current plan in the Neon console). Instant restore works on root branches. Before any risky migration, also create a
branch named `before-<change>-<date>` as a fixed snapshot.

### Restore drill (do it on preprod first, every quarter)

1. Note the time just before the problem (UTC).
2. Neon console → project → Branches → the branch → **Restore** → "From history", pick the time.
   Neon keeps the replaced state as a backup branch, so a restore can itself be undone.
3. To look before restoring: create a new branch from that time instead, point a local run at it
   (`application-local.yaml` URL), and check the data.
4. After the restore, the app reconnects by itself (readiness goes DOWN then UP). Run the smoke test below.
5. Write down how long it took; the target is under 30 minutes.

Never run a restore or reset on prod without a second person agreeing. Liquibase changes are additive, so an older
app version can run on a newer schema during a rollback.

### Smoke test after a deploy or restore

1. `/actuator/health/readiness` is UP.
2. Sign in as the platform admin; the Tenants page lists agencies.
3. Sign in as an agency user; the Leads page loads and a test lead can be added and deleted.
4. `hrcrm_errors_unexpected_total` did not move.

## 5. Load baseline

`ManyTenantsLoadIntegrationTest` (real PostgreSQL 16 in Docker) runs 30 agencies writing and reading leads at the
same time on 12 threads through a pool of only 5 connections, so each connection serves many schemas in turn.
Every agency must see exactly its own leads. Measured on a developer laptop on 2026-12-19: 30 schemas created in
3.5 s, 300 requests in 0.39 s, p50 5 ms, p95 25 ms. Neon adds network time per query (Singapore region, app in
Render Singapore); re-measure on preprod before large customers go live.

## 6. Common problems

| Symptom | Where to look |
|---|---|
| Readiness DOWN | Neon status, `DB_PASS`, compute suspended on the Free plan (first query wakes it) |
| Emails not arriving | `hrcrm_emails_total{result="dead"}`, `GET /api/platform/notifications/emails`, `app.mail.enabled`, SMTP login |
| Agency stuck in "setting up" | platform Tenants page → provisioning steps → Retry |
| AI calls refused with 409 | the agency's calling hours and do-not-call list (Calling rules page), plan feature |
| "Score with AI" missing | `app.ai.enabled` and `ANTHROPIC_API_KEY`, plan includes AI calling |
| 402 answers | the agency's subscription is suspended or expired, or a plan limit was reached |
