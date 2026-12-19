# Environments, database and email

## Environments

| Env       | Spring profile | Backend env file | Database                  | Frontend (Vite) file  |
|-----------|----------------|------------------|---------------------------|-----------------------|
| local     | `local`        | `.env.local`     | local Docker Postgres (to be set up) | `hr-frontend/.env.development` |
| pre-prod  | `preprod`      | `.env.preprod`   | not set up yet            | `hr-frontend/.env.preprod`     |
| prod      | `prod`         | `.env.prod`      | Neon, database `hr-crm` (Singapore) | `hr-frontend/.env.production`  |
| offline   | `h2`           | none             | in-memory H2 (lost on restart) | `hr-frontend/.env.development` |

- **Rule:** plain settings (database URL, frontend and webhook URLs, SMTP host, sender, flags) are
  committed in `app/src/main/resources/application-<env>.yaml`. Only secrets are environment
  variables: `DB_PASS`, `JWT_SECRET`, `MAIL_USERNAME`, `MAIL_PASSWORD`,
  `BOOTSTRAP_ADMIN_PASSWORD`, `VOICE_SANDBOX_WEBHOOK_SECRET`, provider keys `VOICE_<NAME>_API_KEY`
  and `SUPABASE_SERVICE_KEY` (only when `app.storage.provider: supabase`).
- Backend env files (secrets only) live in the repo root and are **git-ignored**. Copy the matching
  `.env.<env>.example` and fill it in. On a server set the same variables in the host's environment.
- `local`, `preprod` and `prod` all pull in the `postgres` profile (`application-postgres.yaml`
  in the `app` module) through `spring.profiles.group`.
- Frontend `.env.*` files hold only public `VITE_*` values and are committed.
  `npm run dev`, `npm run dev:preprod`, `npm run build:preprod`, `npm run build:prod`.

Start everything: `sh scripts/run/start.sh <local|preprod|prod|h2>` after
`sh ./mvnw clean package -DskipTests`. `scripts/local/start-local.sh` still works: it uses
`local` when `.env.local` exists and falls back to `h2`.

## Database: Neon

One Neon project, one branch per environment (`main`, `preprod`, `dev`), one database `hrcrm`
in each, and **one schema per module** of the single app:

| Module     | Schema     |
|------------|------------|
| `auth`     | `auth`     |
| `platform` | `platform` |
| `tenant`   | `tenant`   |

On first start the app creates each schema, then runs that module's Liquibase changelog in it
(each schema keeps its own `databasechangelog`). Hibernate validates the tables against the entities.

Why one database with schemas: modules never query another module's tables, there is a single
connection string per environment, and it fits Neon's free-tier limits.

Databases created before the modular-monolith change have old `auth_svc`, `platform_svc`,
`tenant_svc` and `lead_svc` schemas. The app no longer uses them; drop them when convenient
(`DROP SCHEMA auth_svc CASCADE;` and so on).

Connection string: Neon console → branch → **Connect** → choose the **direct** host (not the
`-pooler` one, because Hikari already pools and Liquibase needs a real session). Convert
`postgresql://USER:PASS@HOST/hrcrm?sslmode=require` into `spring.datasource.url:
jdbc:postgresql://HOST/hrcrm?sslmode=require` and `spring.datasource.username: USER` in
`application-<env>.yaml`, and `DB_PASS=PASS` in the env file. Use the direct host even though Neon shows the
`-pooler` one first: every request sets its tenant's schema on the connection, which the pooler does not keep.

`spring.datasource.hikari.minimum-idle: 0` lets Neon suspend the compute when idle (saves free-tier hours); the first
request after a pause takes a few seconds.

First users: `local` seeds the demo users (`owner@hrcrm.local` / `Owner123!` …). `preprod` and
`prod` create only one platform admin from `app.bootstrap.admin-email` / `BOOTSTRAP_ADMIN_PASSWORD`,
and only when the users table is empty; that admin must change the password on first login.

## Invitation emails

New users are invited, never given a password (Phase 2.1). A tenant's first admin (created with the
tenant), extra tenant admins added by the platform, and users added by a tenant admin each get an
email with a single-use link, `<app.mail.login-url>/accept-invitation#token=…`. On that page they
choose their password and accept the terms; only then can they sign in. They then get an
"account is active" email.

| Setting (`application.yaml`)        | Default | Meaning                                          |
|-------------------------------------|---------|--------------------------------------------------|
| `app.invitations.expiry`            | `48h`   | how long a link works                            |
| `app.invitations.resend-cooldown`   | `1m`    | least time between two sends of one invitation   |
| `app.invitations.max-sends`         | `5`     | sends allowed for one invitation, first included |

Only a SHA-256 hash of the token is stored, and the token is never logged. Resending replaces the
link; withdrawing an invitation removes the pending user. Emails are sent after the change is
saved, on a background thread; a mail failure is logged and can be fixed with "Resend".

Local (`application-local.yaml`) sends through Gmail with `app.mail.redirect-to` set to your own Gmail address:
every email lands in your inbox, with the real recipient in the subject (`[for client@x.com] …`), so local tests
never reach real people. Set `app.mail.enabled: false` to only log, or point `spring.mail.*` at Mailpit
(`localhost:1025`, no auth, no TLS) for a local inbox. The seeded demo users are already active.

| Setting | Where | Notes |
|---|---|---|
| `spring.mail.host`, `port`, TLS (`starttls.enable`, `starttls.required`), timeouts | `application*.yaml` | STARTTLS is required, so the login never travels in clear text |
| `spring.mail.username` | `application-<env>.yaml` or `MAIL_USERNAME` | the SMTP login; not a secret |
| `MAIL_PASSWORD` | env only | the SMTP password, Brevo SMTP key or Gmail app password |
| `app.mail.enabled` | `application-<env>.yaml` | `false` = log only |
| `app.mail.from`, `from-name`, `reply-to` | `application-<env>.yaml` | Gmail only sends as the signed-in address or a "Send mail as" alias |
| `app.mail.redirect-to` | `application-<env>.yaml` | local/test only; **always empty in production** |

Gmail: the password is a 16-letter app password (Google Account, Security, 2-Step Verification on, App
passwords), not the account password; changing the Google password revokes it. "535 Username and Password not
accepted" means a wrong or revoked app password, or the env variable never reached the app (IntelliJ does not
read `.env.local`: add the variable to the run configuration). A personal Gmail sends at most 500 emails per
24 hours. On Render, delete any old SMTP or mail variables other than `MAIL_PASSWORD` (and `MAIL_USERNAME`
if used): they override the YAML.

Plain SMTP, so any provider works:

| Provider  | `spring.mail.host`                | port      | MAIL_USERNAME / MAIL_PASSWORD (env)  |
|-----------|-----------------------------------|-----------|--------------------------------------|
| Brevo     | `smtp-relay.brevo.com`            | 587       | SMTP login / SMTP key                |
| Resend    | `smtp.resend.com`                 | 587       | `resend` / API key                   |
| Amazon SES| `email-smtp.<region>.amazonaws.com` | 587     | SES SMTP credentials                 |
| Gmail     | `smtp.gmail.com`                  | 587       | address / app password               |

`app.mail.from` must be an address or domain verified with the provider. With `app.mail.enabled: false`
(the local default) the service only logs `Would have sent to … : <subject>`.

## Document storage

Files attached to leads, clients and properties go through `DocumentStorage` (`tenant/documents/storage`).

| Setting | Where | Notes |
|---|---|---|
| `app.storage.provider` | `application-<env>.yaml` | `local` (default, files under `app.storage.local.root`, for development) or `supabase` |
| `app.storage.supabase.url` | `application-<env>.yaml` | `https://<project-ref>.supabase.co` |
| `app.storage.supabase.bucket` | `application-<env>.yaml` | a **private** bucket, one per environment (e.g. `hrcrm-documents-preprod`) |
| `SUPABASE_SERVICE_KEY` | env only | service-role key; used only by the backend, never logged or sent to the browser |
| `app.storage.max-file-size`, `app.storage.link-ttl` | `application.yaml` | 10MB and 5m by default |

Keys are `<tenant id>/<record type>/<record id>/<document id>-<file name>`. Downloads use signed links
that expire after `link-ttl`; the local provider streams through the app instead. Allowed types are
checked by extension and by the file's first bytes. Stored bytes count toward the plan's
`storageLimitMb`. The app refuses to start with `provider: supabase` if the URL, bucket or key is missing.

## AI lead scoring (Claude)

The `ai` module is the only code that calls the Claude API (official Anthropic Java SDK, `ClaudeApiClient`).
It scores a lead from 0 to 100 and suggests the next step, in the background, never on a web request.

| Setting | Where | Notes |
|---|---|---|
| `app.ai.enabled` | `application-<env>.yaml` | `false` by default; set `true` per environment to switch AI on |
| `ANTHROPIC_API_KEY` | env only | Claude API key; never logged. AI stays off while it is empty |
| `app.ai.model`, `app.ai.effort` | `application.yaml` | `claude-opus-5-5`, effort `low` (scoring is a classification task) |
| `app.ai.fallbacks` | `application.yaml` | `true`: a refused request is retried by the API on another model |
| `app.ai.lead-scoring.after-calls` | `application.yaml` | `true`: a lead is rescored after each answered AI call |

Only the lead's status, source, interest, call counts, open tasks, the latest notes and call summaries are
sent; never its name, phone number or email. Each call is logged with its token counts (no content). The
agency's plan must include AI calling. Tests mock the API with WireMock.
