# AI Calling Centre: environment and local setup

## Settings (`tenant` module, configured in `app/src/main/resources/application.yaml`)

| Variable | Default | Meaning |
|---|---|---|
| `voice.sandbox-enabled` (application file) | `true` | Only the sandbox (mock) provider can place calls. Keep `true` in development. |
| `voice.live-calls-authorized` (application file) | `false` | Must be set to `true` (and sandbox off) before any real provider may dial. Requires the owner's explicit go-ahead. |
| `voice.public-webhook-base-url` (application file) | `http://localhost:8080` | Public URL providers use to reach the webhook endpoint. Use an HTTPS tunnel in local testing. |
| `voice.calling.lead-cooldown-seconds` | `60` | Minimum gap between two AI calls to the same lead. |
| `voice.calling.poll-interval-seconds` | `60` | Status check with the provider while a call runs (fallback for lost webhooks). |
| `voice.calling.poll-give-up-minutes` | `180` | A call with no final status after this long is closed as `STATUS_UNKNOWN`. |
| `voice.calling.max-attempts` | `5` | Attempts before a failing background job moves to the dead-letter state. |
| `voice.calling.worker-enabled` | `true` | Runs the background job worker (tests turn it off). |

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
2. Start the app with `sh scripts/run/start.sh local` (or `h2`).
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
`tenant/src/test/java/com/fms/hr_crm/tenant/voice/` (unit tests) and `app/src/test/java/com/fms/hr_crm/tenant/voice/` (integration tests) and use the `test` profile (in-memory H2).

## Setting up Bolna (when you're ready to test it)

Nothing below places a call until `voice.sandbox-enabled: false` **and** `voice.live-calls-authorized: true`.

1. In the Bolna dashboard, create the agent (prompt, voice, language) and connect telephony (Exotel, Vobiz or Plivo for India). Note the agent id and the caller number. Trial accounts can only call verified numbers.
2. Put the API key in the server environment, e.g. `VOICE_BOLNA_API_KEY=bn-...`. It never goes into the database or the browser.
3. In **AI Calling Centre → Providers & Pricing**, add a Bolna provider: API key reference `VOICE_BOLNA_API_KEY`, agent id, caller number in E.164, and whether the number is registered for service (1600) or promotional (140) calls.
4. Copy the **Webhook URL** shown on the provider card into the Bolna agent's webhook setting. It must be reachable from the internet (set `voice.public-webhook-base-url` in the application file, e.g. an HTTPS tunnel locally). Optional: add a custom header `X-Webhook-Token` in Bolna and put the same value in a `VOICE_BOLNA_WEBHOOK_TOKEN` variable referenced as the provider's webhook secret. Bolna sends from 13.203.39.153, 13.126.9.249 and 13.202.133.53 if you want a firewall rule.
5. Optional, only if you confirm the unit with Bolna: settings `reported_cost_unit=CENTS` (or `UNITS`) and `reported_cost_currency=USD` to store Bolna's own reported cost next to the CRM estimate.
6. Click **Check setup**. When it says ready, and with the owner's go-ahead, turn sandbox off and live calls on, then try one call to a number you own.
