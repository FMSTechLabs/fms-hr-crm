# AI Calling Centre: environment and local setup

## Settings (hr-tenant-service)

| Variable | Default | Meaning |
|---|---|---|
| `VOICE_SANDBOX_ENABLED` | `true` | Only the sandbox (mock) provider can place calls. Keep `true` in development. |
| `VOICE_LIVE_CALLS_AUTHORIZED` | `false` | Must be set to `true` (and sandbox off) before any real provider may dial. Requires the owner's explicit go-ahead. |
| `VOICE_PUBLIC_WEBHOOK_BASE_URL` | `http://localhost:8080` | Public URL providers use to reach the webhook endpoint (Phase 2). Use an HTTPS tunnel in local testing. |

## Provider secrets

Secrets are never stored in the database or typed into the UI. Each provider configuration stores only the
**name** of an environment variable, which must start with `VOICE_` (other names such as `JWT_SECRET` are refused).

Examples (names are up to you):

```bash
export VOICE_BOLNA_API_KEY=...            # Bolna API key
export VOICE_BOLNA_WEBHOOK_SECRET=...     # if Bolna webhook signing is used
export VOICE_SANDBOX_WEBHOOK_SECRET=any-random-string   # sandbox provider signs its webhooks with this
```

Then, in **AI Calling Centre → Providers & Pricing**, enter `VOICE_BOLNA_API_KEY` in "API key variable name".
The page shows "✓ set" when the server can see the variable. The value is never returned by the API.

## Running locally

1. Build: `sh ./mvnw clean install -DskipTests` (the empty `UserRole.java` that broke the build is removed on this branch).
2. Start registry, gateway, auth and tenant services as in `docs/FEATURES.md` §8, with the `local` profile.
   Export a sandbox secret before starting tenant-service, e.g. `export VOICE_SANDBOX_WEBHOOK_SECRET=dev-secret`.
3. `cd hr-frontend && npm run dev`, open http://localhost:5173/, sign in as a tenant admin.
4. Open **Providers & Pricing**, add a provider of type **Sandbox (mock)** with webhook secret variable
   `VOICE_SANDBOX_WEBHOOK_SECRET`, tick Enabled, then **Check setup**: it should say "Ready to place calls".
5. Add pricing and use **Estimate** to see how a call length is billed.

## Sandbox test numbers

The sandbox picks the outcome from the last digit of the number dialled (or the `mock_scenario` variable):

| Last digit | Outcome |
|---|---|
| 1 or 0 | HOT (interested, wants a site visit) |
| 2 | WARM |
| 3 | COLD |
| 4 | NOT_INTERESTED (opts out) |
| 5 | CALLBACK_REQUESTED |
| 6 | No answer |
| 7 | Busy |
| 8 | Invalid number |
| 9 | Provider failure |

## Tests

`sh ./mvnw test` runs everything. The voice tests live under
`hr-tenant-service/src/test/java/com/fms/hr_crm/tenant/voice/` and use the `test` profile (in-memory H2).
