# AI Calling Centre API (Phase 1)

All endpoints are under `/api/tenant/voice`, need a JWT, and take the tenant from the token. Phase 1 endpoints
are **tenant admin only** (`TENANT_ADMIN`); other roles get 403. Errors use the service's usual
`{status, error, message, timestamp}` body.

## Providers

| Method | Path | Description |
|---|---|---|
| GET | `/providers/types` | Every installed provider adapter with its capabilities, status (`AVAILABLE` / `PENDING`), notes and official doc links |
| GET | `/providers` | The tenant's provider configurations |
| GET | `/providers/{id}` | One configuration (404 if it belongs to another tenant) |
| POST | `/providers` | Create. Body: `name`*, `providerType`*, `telephonyProvider`, `baseUrl` (https), `credentialRef` / `webhookSecretRef` (`VOICE_…` variable names), `providerAgentId`, `fromNumber` (E.164), `callerNumberPurpose` (`SERVICE`/`PROMOTIONAL`), `settings` (non-secret strings), `enabled`, `defaultConfig`, `maxConcurrentCalls`, `requestsPerSecond`, `connectTimeoutMs`, `readTimeoutMs` |
| PUT | `/providers/{id}` | Partial update (same fields except `providerType`) |
| DELETE | `/providers/{id}` | Delete (also deletes its pricing) |
| POST | `/providers/{id}/test` | Readiness check: `{ready, issues[]}`. Never contacts the provider or places a call |

Responses include `credentialConfigured` / `webhookSecretConfigured` booleans, never secret values.

## Pricing

| Method | Path | Description |
|---|---|---|
| GET | `/costs?providerConfigId=` | Pricing rows (optionally for one provider) |
| GET | `/costs/{id}` | One row |
| POST | `/costs` | Create. Body: `providerConfigId`*, `effectiveFrom`*, `effectiveTo`, `currency`*, `aiRatePerMinute`*, `aiBillingIntervalSec`*, `telephonyRatePerInterval`*, `telephonyBillingIntervalSec`*, `roundingMode`* (`UP`/`NEAREST`/`EXACT`), `minimumBillableSec`, `numberRentalMonthly`, `additionalChargePerCall`, `taxPercent`. Date ranges for one provider may not overlap (409) |
| PUT | `/costs/{id}` | Full update |
| DELETE | `/costs/{id}` | Delete |
| POST | `/costs/estimate` | `{costConfigurationId, durationSeconds}` → billable seconds per component, costs, tax, total |

Billing example: AI ₹6/min billed per 60 s, telephony ₹0.50 per 60 s, 18 % tax. A 30-second call is billed
as a full minute of each: (6.00 + 0.50) × 1.18 = **₹7.67**, not half of that.

## Calls (Phase 2): admins and agents

Agents can only call, list and open calls for leads assigned to them. Viewers get 403.

| Method | Path | Description |
|---|---|---|
| POST | `/calls` | Queue an AI call. Body `{leadId*, providerConfigId}` (default provider if omitted). Optional header `Idempotency-Key` (same key → same call). Returns **202** with the call. 409 if the lead already has an active call, was called in the last 60 s, or the provider isn't ready (the message lists why); 400 if the lead has no valid phone |
| GET | `/calls?leadId=&status=&providerType=&from=&to=&page=&size=` | Call history, newest first (`size` ≤ 100). Phone numbers are masked |
| GET | `/calls/{id}` | Details: call, timeline events, transcript, recording URL, summary, error detail |
| POST | `/calls/{id}/terminate` | Stop a call. Queued calls are cancelled locally; for Bolna this calls `POST /call/{id}/stop`, which only works before the call connects (409 otherwise) |

## Provider webhooks (public, no JWT)

`POST /api/tenant/voice/webhooks/{provider}/{providerConfigId}` (e.g. `/webhooks/bolna/<id>`). The exact URL is shown
on each provider card (`webhookUrl`) and must be pasted into the provider's agent settings. Allowed by the tenant module's security chain
without a token; each provider's own check applies:

- **Bolna**: no signature exists, so the CRM re-reads the call from Bolna's API before trusting anything. If the
  configuration has a webhook secret, the request must also carry it in the `X-Webhook-Token` header (custom header set
  in Bolna's dashboard; header name can be changed with the `webhook_token_header` setting).
- **Sandbox**: HMAC-SHA256 signature (`X-Mock-Signature`, `X-Mock-Timestamp`).

Responses: 200 `{accepted, duplicates}`; 401 if verification fails or the URL is unknown; 400 for an unreadable payload.
