# Environments, database and email

## Environments

| Env       | Spring profile | Backend env file | Database                  | Frontend (Vite) file  |
|-----------|----------------|------------------|---------------------------|-----------------------|
| local     | `local`        | `.env.local`     | Neon branch `dev`         | `hr-frontend/.env.development` |
| pre-prod  | `preprod`      | `.env.preprod`   | Neon branch `preprod`     | `hr-frontend/.env.preprod`     |
| prod      | `prod`         | `.env.prod`      | Neon branch `main`        | `hr-frontend/.env.production`  |
| offline   | `h2`           | none             | in-memory H2 (lost on restart) | `hr-frontend/.env.development` |

- Backend env files live in the repo root and are **git-ignored**. Copy the matching
  `.env.<env>.example` and fill it in. On a server you can set the same variables in the
  host's environment instead of using a file.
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
| `lead`     | `lead`     |

On first start the app creates each schema, then runs that module's Liquibase changelog in it
(each schema keeps its own `databasechangelog`). Hibernate validates the tables against the entities.

Why one database with schemas: modules never query another module's tables, there is a single
connection string per environment, and it fits Neon's free-tier limits.

Databases created before the modular-monolith change have old `auth_svc`, `platform_svc`,
`tenant_svc` and `lead_svc` schemas. The app no longer uses them; drop them when convenient
(`DROP SCHEMA auth_svc CASCADE;` and so on).

Connection string: Neon console → branch → **Connect** → choose the **direct** host (not the
`-pooler` one, because Hikari already pools and Liquibase needs a real session). Convert
`postgresql://USER:PASS@HOST/hrcrm?sslmode=require` into:

```
DB_URL=jdbc:postgresql://HOST/hrcrm?sslmode=require
DB_USER=USER
DB_PASS=PASS
```

`DB_POOL_MIN_IDLE=0` lets Neon suspend the compute when idle (saves free-tier hours); the first
request after a pause takes a few seconds.

First users: `local` seeds the demo users (`owner@hrcrm.local` / `Owner123!` …). `preprod` and
`prod` create only one platform admin from `BOOTSTRAP_ADMIN_EMAIL` / `BOOTSTRAP_ADMIN_PASSWORD`,
and only when the users table is empty; that admin must change the password on first login.

## Email when a user is created

Every user created through `POST /auth/register` (new tenant admins from the platform, users
added by a tenant admin) gets a welcome email with the login link (`APP_BASE_URL`), their email
and temporary password. Outside `local`/`h2` the user must change that password on first login
(`AUTH_FORCE_PASSWORD_CHANGE`, default `true`).

The email is sent after the user is saved, on a background thread; a mail failure is logged and
never blocks user creation.

Plain SMTP, so any provider works:

| Provider  | MAIL_HOST                         | MAIL_PORT | MAIL_USERNAME / MAIL_PASSWORD        |
|-----------|-----------------------------------|-----------|--------------------------------------|
| Brevo     | `smtp-relay.brevo.com`            | 587       | SMTP login / SMTP key                |
| Resend    | `smtp.resend.com`                 | 587       | `resend` / API key                   |
| Amazon SES| `email-smtp.<region>.amazonaws.com` | 587     | SES SMTP credentials                 |
| Gmail     | `smtp.gmail.com`                  | 587       | address / app password               |

`MAIL_FROM` must be an address or domain verified with the provider. With `MAIL_ENABLED=false`
(the local default) the service only logs `Would have sent to … : <subject>`.
