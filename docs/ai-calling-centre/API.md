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
