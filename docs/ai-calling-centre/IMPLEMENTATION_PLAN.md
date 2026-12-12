# AI Voice Calling Centre: architecture and implementation plan

Status: **Phases 1 and 2 implemented** on branch `feature/ai-calling-centre` (plan approved 2026-12-12). Phase 2 uses Bolna as the first real provider; it is built from Bolna's docs and has not yet been run against a live Bolna account. Phase 3 not started.
Date: 2026-12-12

---

## 1. What the existing CRM looks like (inspection findings)

| Area | What is there today | What it means for this feature |
|---|---|---|
| Backend | Maven multi-module, Java 17, Spring Boot 3.5.4, Spring Cloud (Eureka-style registry, custom reactive gateway), Lombok, MapStruct, OpenFeign | Follow the same stack. No new frameworks needed for Phase 1. |
| Where the real-estate CRM lives | `hr-tenant-service` (port 8088). Lead, Client, Property, Appointment, Task, Deal, Note, Team, CompanySettings all live here, package `com.fms.hr_crm.tenant` | The calling centre must read leads/properties and write tasks/appointments/leads. Putting it here avoids cross-service joins and lets "update lead + create task + mark webhook processed" run in one DB transaction (idempotency). |
| `hr-lead-service` | Recruitment-candidate leads (the older HR product), not the real-estate leads shown in the CRM screens | Not used by this feature. |
| Old `hr-calling-service` | Deleted in `45ca15b`; code at `9b57744`. Twilio/Plivo/Telnyx *telephony* adapters, campaign scheduler, masked phones, own login, Flyway, dials `hr-lead-service` leads | Patterns are reusable (provider interface + config selection, campaign orchestrator). The code is not: it bridges a human recruiter to a lead, has its own auth, Flyway, and talks to the wrong lead service. |
| IDs | Every tenant-service entity uses `UUID` with `@UuidGenerator(style = TIME)` (CLAUDE.md says `Long`, but the code uses UUID everywhere) | New entities use UUID to stay consistent with Lead/Task/Appointment foreign keys. |
| Entities | `BaseEntity` gives `created_at` / `updated_at` via JPA auditing; Lombok `@Builder`; enums stored as strings | Same pattern. |
| DTOs | Java `record`s with a static `from(entity)` factory | Same pattern. |
| Migrations | Liquibase XML, `db/changelog/changes/NNN-description.xml`, master includes 001–011; manual `LiquibaseConfig` bean | New files start at `012-`. |
| DB | H2 in-memory for `local` profile, PostgreSQL in `application.yaml` | Migrations must run on both (no Postgres-only types such as `JSONB`; use `TEXT` for JSON payloads). |
| Auth | `JwtAuthFilter` puts a `TenantUser` (userId, email, role, tenantId, userType) in the security context. Roles in the JWT: `TENANT_ADMIN`, `TENANT_AGENT`, `TENANT_VIEWER`. Controllers split by path (`/api/tenant/admin`, `/agent`, `/viewer`) **but no endpoint checks roles** (known issue). `tenantId` always comes from the JWT | New endpoints take `tenantId` from the JWT and add real role checks with `@PreAuthorize` (method security turned on for this service; existing endpoints are not changed). |
| Errors | `GlobalExceptionHandler`: `IllegalArgumentException` → 400, `IllegalStateException` → 409, Feign → downstream status, else 500 with generic message | New code uses the same handler and adds a few specific exceptions mapped to 404/403/502/503. |
| Gateway | Path-prefix routing; `/api/tenant/**` → tenant-service | No gateway change needed; webhooks live under `/api/tenant/voice/webhooks/**`. |
| Queues / background jobs | None. No `@EnableScheduling`, `@Async`, Kafka, RabbitMQ or Redis in any running service | Introduce a **database-backed job queue** plus `@Scheduled` workers (see §5). No new infrastructure to run. |
| Notifications | None. No notification table, no bell in the UI, no email/WhatsApp sender (the WhatsApp service is docs only) | Add a small in-app notification module with a channel interface, so email/WhatsApp can be plugged in later. |
| Lead model | `status` (NEW → CLOSED_LOST pipeline), no interest level, no "do not call" flag, `phone` free text | Additive columns only (see §4.3). Existing status pipeline is not touched. |
| Tests | No tests in any service module (only an empty root test) | This feature brings its own unit + `@SpringBootTest` tests and WireMock for provider HTTP. |
| Frontend | React 19 + Vite + TS, axios, react-router 7, inline style objects + CSS variables, no UI library. Tenant pages under `src/pages/tenant/`, sidebar links chosen by role. There is **no lead details page** in the tenant CRM (only the list) | New pages follow the same style. "AI Call" goes on a new lead details view (or a row action on the leads list, see §8). |
| Build | Master does not build: `hr-auth-service/.../entity/UserRole.java` is fully commented out | Deleting that empty file is needed before tests can run. I'll include it on the feature branch as a separate commit. |

### Decision: where the module lives

**Recommendation: a new package `com.fms.hr_crm.tenant.voice` inside `hr-tenant-service`, not a new microservice.**

Why: your spec says not to add unnecessary microservices; the leads, properties, tasks and appointments it updates are all in tenant-service; webhook idempotency is simplest when the "processed" marker and the lead/task changes commit in one transaction. The package is self-contained (own entities, repositories, controllers, Liquibase files prefixed `voice`), so it can be lifted into its own service later if call volume needs separate scaling.

---

## 2. Architecture

```
                  ┌──────────────────────── hr-tenant-service ────────────────────────┐
 React UI ──JWT──▶│ voice.api      (controllers, DTOs, @PreAuthorize)                   │
                  │   │                                                                │
                  │ voice.app      CallOrchestrator · CampaignService · QualificationSvc│
                  │   │            LeadUpdateService · CostEngine · SpendGuard          │
                  │   │            ComplianceGuard (opt-out, consent, calling hours)   │
                  │   ▼                                                                │
                  │ voice.queue    DB job queue + @Scheduled workers (dial, retry, DLQ) │
                  │   │                                                                │
                  │ voice.provider VoiceProviderRegistry ──▶ VoiceProviderAdapter      │
                  │                 ├─ mock/      (sandbox, Phase 1)                   │
                  │                 ├─ bolna/     ├─ sarvam/   ├─ vapi/                │
                  │                 ├─ retell/    └─ gnani/                            │
                  │                each: Feign client, own DTOs, WebhookTranslator,    │
                  │                SignatureVerifier, capability descriptor            │
                  │   ▲                                                                │
 Provider ──POST──┼─ /api/tenant/voice/webhooks/{provider}/{configId}  (public, signed) │
                  │   → raw event stored (voice_webhook_events) → translated → applied │
                  │                                                                    │
                  │ existing: LeadService · TaskService · AppointmentService ·         │
                  │           PropertyService (read-only facts for the AI)             │
                  │ new: notification module (in-app now; email/WhatsApp later)        │
                  └────────────────────────────────────────────────────────────────────┘
```

Rules that keep provider independence:

1. Business code (`voice.app`, `voice.queue`, `voice.api`) only sees `VoiceProviderAdapter` and the normalized models in `voice.provider.model`. It never imports anything from `voice.provider.<vendor>`.
2. Each vendor package holds its own request/response DTOs, Feign client, webhook translator and signature verifier. Nothing leaks out.
3. Which adapter is used is data, not code: `voice_provider_configs` row → agent → campaign (campaign can override). Switching provider = changing a config row.
4. Pricing lives in `voice_cost_configurations`, never in code.

### 2.1 Provider abstraction (adapted from your interface)

```java
public interface VoiceProviderAdapter {
    ProviderType providerType();                        // MOCK, BOLNA, SARVAM, VAPI, RETELL, GNANI
    ProviderCapabilities capabilities();                // languages, recording, transcript, cost reporting,
                                                        // native telephony / SIP / external telephony,
                                                        // signature scheme, integration status (VERIFIED/PENDING)
    CallInitiationResult initiateCall(ProviderContext ctx, OutboundCallRequest request);
    ProviderCallSnapshot getCall(ProviderContext ctx, String providerCallId);   // status + usage + transcript refs
    void terminateCall(ProviderContext ctx, String providerCallId);
    WebhookVerification verifyWebhook(ProviderContext ctx, String rawBody, Map<String,String> headers);
    List<NormalizedCallEvent> translateWebhook(ProviderContext ctx, String rawBody, Map<String,String> headers);
    boolean supportsLanguage(LanguageCode language);
}
```

Changes from the spec's version, and why:
- `handleWebhook(...)` is split into **verify** and **translate**. The adapter returns normalized events; the CRM decides what to do with them. That keeps lead/task logic out of adapters and makes duplicate-delivery handling one shared code path.
- `getCallStatus` and `getUsage` are merged into one `getCall` snapshot (most providers return both from one "get call/execution" endpoint).
- `ProviderContext` carries the resolved config (base URL, credential looked up from env/secret, provider-side agent id, from-number, webhook URL) so adapters are stateless and one adapter can serve several tenants/configs.

Normalized models (`voice.provider.model`): `OutboundCallRequest` (E.164 number, language, agent runtime config, CRM correlation id, dynamic variables), `CallInitiationResult`, `ProviderCallSnapshot`, `NormalizedCallEvent` (type: QUEUED, RINGING, ANSWERED, NO_ANSWER, BUSY, FAILED, COMPLETED, TRANSCRIPT_READY, RECORDING_READY, ANALYSIS_READY, USAGE_REPORTED, plus provider event id for dedup), `NormalizedCallStatus`, `CallUsage` (duration seconds, billable seconds, provider cost + currency), `TranscriptSegment`, `ProviderCapabilities`.

`VoiceProviderRegistry` collects every adapter bean (Spring `List<VoiceProviderAdapter>`), indexes by `ProviderType`, and refuses to return an adapter whose integration status is `PENDING` unless sandbox mode is on.

### 2.2 Resilience per adapter
- Feign clients with per-provider connect/read timeouts (config, defaults 3s/10s).
- Retries with exponential backoff + jitter, **only for idempotent reads and for "initiate" when the provider supports an idempotency key**; otherwise a failed initiate is re-queued by the job queue, not re-sent inline (avoids double-dialling).
- Per-provider rate limiter and circuit breaker via Resilience4j (`spring-cloud-starter-circuitbreaker-resilience4j`, managed by the Spring Cloud BOM already imported, so no version conflict).
- Provider errors mapped to `ProviderException(kind = AUTH | RATE_LIMITED | INVALID_NUMBER | UNAVAILABLE | BAD_REQUEST)`; only UNAVAILABLE/RATE_LIMITED are retried.

### 2.3 Sandbox mode
`voice.sandbox-enabled=true` (default in `local` profile and tests): only the `MOCK` adapter can place calls. The mock adapter simulates the full lifecycle (ringing → answered/no-answer/busy/failed → transcript → qualification payload → usage) by posting signed webhooks to the CRM's own webhook endpoint, so the real webhook path is exercised. Scenarios are picked by the last digit of the test number or a `scenario` variable (HOT, WARM, CALLBACK, NOT_INTERESTED, NO_ANSWER, INVALID_NUMBER, DUPLICATE_WEBHOOK). Real providers additionally require `voice.live-calls-authorized=true`, which is **false by default** and must be switched on by you.

---

## 3. Provider research (official docs, checked 2026-12-12)

| Provider | Outbound call API | Webhooks / signature | Indian telephony | Status for us |
|---|---|---|---|---|
| **Bolna** | `POST https://api.bolna.ai/call`, Bearer key, `agent_id` + `recipient_phone_number` (E.164) required, optional `from_phone_number`, `scheduled_at`, `user_data`; returns an execution id ([docs](https://www.bolna.ai/docs/api-reference/calls/make)) | Execution object posted to the agent's webhook URL on every status change. **No signature documented**, so the CRM re-fetches `GET /executions/{id}` before applying a webhook; an optional shared token header can be added in Bolna's dashboard | Documented guides for Exotel and Vobiz outbound ([Exotel](https://www.bolna.ai/docs/exotel-outbound-calls), [Vobiz](https://www.bolna.ai/docs/vobiz-outbound-calls)), plus Plivo/Twilio | **Implemented in Phase 2** (not yet tested live). Needs your API key, a Bolna agent id and a caller number. |
| **Sarvam AI** | Instant Outbound API under `apps.sarvam.ai`, scoped by org + workspace, OpenAPI spec published; Campaigns API for batches ([docs](https://docs.sarvam.ai/voice-agents/api/instant-outbound/create.md)) | Sarvam POSTs a webhook after each outbound attempt | Guides for Exotel, Twilio, Smartflo, Pulse, Intalk, Vobiz, Plivo, or rent a number from Sarvam ([deploy](https://docs.sarvam.ai/conversations/deploy/overview.md)); some pages still have TODOs | **Partly verified.** Must read the OpenAPI spec for auth header and body before coding. Strong on Hindi/Hinglish. |
| **Retell AI** | `POST /v2/create-phone-call` with `from_number` (bought or imported into Retell) and `to_number` ([docs](https://docs.retellai.com/api-references/create-phone-call.md)) | `x-retell-signature` = `v={ms timestamp},d={hex}`, verified with the webhook-badged API key; SDK `verify` helper ([docs](https://docs.retellai.com/features/secure-webhook.md)) | Exotel publishes a Retell elastic-SIP guide ([Exotel](https://docs.exotel.com/dynamic-sip-trunking/connect-exotel-sip-trunking-to-retell-ai)); Indian-number SIP termination in India must be confirmed with Retell | **Verified API shape**, India route pending confirmation. |
| **Vapi** | `POST https://api.vapi.ai/call` with `assistantId` or inline `assistant`, `phoneNumberId`, `customer.number`; Bearer key ([docs](https://docs.vapi.ai/api-reference/calls/create-phone-call)) | Server URL set on assistant or phone number; server messages documented | BYO SIP trunk (e.g. Exotel). Plivo's docs say Indian numbers don't work with Vapi because TRAI needs SIP terminated in India (a competitor's claim; confirm with Vapi) | **API verified, India calling pending/at risk.** |
| **Gnani.ai (Inya)** | Only a documented *test* call: `POST https://api.inya.ai/platform/v1/agents/{botId}/trigger_call`, `x-api-key` ([docs](https://docs.gnani.ai/Platform/Trigger_Call)). Production outbound needs numbers registered via your account manager | Not publicly documented | Via Gnani account team | **Pending.** Adapter skeleton only until Gnani gives production API docs. |

Nothing above will be coded from memory: before each adapter is built (Phase 2+), I re-read that provider's reference page and record the doc URL in the adapter's Javadoc.

### Telephony and compliance (India)
- Keep telephony separate from the AI provider where the provider allows it (Bolna, Sarvam and Retell can use Exotel / Vobiz / Plivo; Vapi only via BYO SIP). Only combinations with a published guide will be enabled; the `voice_provider_configs.telephony_provider` field records which one is in use.
- TRAI TCCCPR (Second Amendment, Feb 2025): promotional calls must come from the **140** series and service/transactional calls from the **1600** series, through a registered entity on DLT; customers can block 140-series calls via DND ([TRAI PR 11/2025](https://cms.trai.gov.in/sites/default/files/2025-02/PR_No.11of2025.pdf)). Property-enquiry follow-ups to people who enquired may count as service calls, and cold outreach as promotional; **your telecom provider / legal adviser should confirm which applies.** The system will record a purpose (PROMOTIONAL / SERVICE) per campaign, block campaigns whose caller number is not marked as registered for that purpose, honour the CRM suppression list, and enforce calling hours. No personal SIMs or unregistered routes.

---

## 4. Database design (tenant-service schema, Liquibase, H2 + Postgres compatible)

All tables: `id UUID PK`, `tenant_id UUID NOT NULL` (except global reference data), `created_at`, `updated_at`, enums as `VARCHAR(50)`, JSON as `TEXT`. Index on `tenant_id` everywhere.

### 4.1 Provider and agent configuration
| Table | Key columns | Notes |
|---|---|---|
| `voice_provider_configs` | tenant_id, name, provider_type, telephony_provider, base_url, `credential_ref` (env/secret **name**, never the key), `webhook_secret_ref`, provider_agent_id, from_number, caller_number_purpose (PROMOTIONAL/SERVICE), settings_json (non-secret provider options), enabled, is_default, max_concurrent_calls, timeouts | UNIQUE (tenant_id, name); at most one default per tenant enforced in service |
| `voice_cost_configurations` | tenant_id, provider_config_id, effective_from/to, currency, ai_rate_per_minute, ai_billing_interval_sec, telephony_rate_per_interval, telephony_billing_interval_sec, rounding_mode (UP/NEAREST), minimum_billable_sec, number_rental_monthly, tax_percent, extra_charges_json | Versioned by effective date; never hardcoded |
| `voice_agents` | tenant_id, name, provider_config_id, active_version_id, status | |
| `voice_agent_versions` | agent_id, version_no, voice_model, voice_id, primary_language, supported_languages, speaking_style, speaking_speed, personality, intro_message, `prompt_template_id` + version, conversation_instructions, max_call_duration_sec, max_silence_sec, interruption_mode, termination_rules_json, qualification_questions_json, follow_up_rules_json | Immutable once used by a call; UNIQUE (agent_id, version_no) |
| `voice_prompt_templates` / `voice_prompt_template_versions` | name, body, variables, version_no | System prompt stored server-side only, never sent to the browser |

### 4.2 Campaigns, calls and events
| Table | Key columns | Notes |
|---|---|---|
| `voice_campaigns` | tenant_id, name, description, agent_id, provider_config_id (override), purpose, selection_criteria_json, scheduled_start_at, calling_window_start/end, timezone, calling_days, max_concurrent_calls, max_attempts_per_lead, retry_interval_min, status (DRAFT/SCHEDULED/RUNNING/PAUSED/STOPPED/COMPLETED/FAILED), paused_reason, daily/monthly spend caps | |
| `voice_campaign_leads` | campaign_id, lead_id, phone_e164 (snapshot), status (PENDING/QUEUED/IN_PROGRESS/DONE/SKIPPED/EXHAUSTED), attempts, next_attempt_at, last_call_id, skip_reason | UNIQUE (campaign_id, lead_id); index (status, next_attempt_at) for the queue |
| `voice_calls` | tenant_id, lead_id, campaign_id, agent_version_id, provider_config_id, provider_type, provider_call_id, phone_e164, direction, status, outcome, started_at, answered_at, ended_at, duration_sec, billable_sec, recording_url, summary, interest_level, estimated_cost, provider_cost, cost_currency, error_code, error_detail, initiated_by_user_id, `idempotency_key` | UNIQUE (provider_type, provider_call_id); UNIQUE (idempotency_key); index (tenant_id, lead_id, created_at) |
| `voice_call_events` | call_id, event_type, occurred_at, provider_event_id, data_json | Timeline for the Call Details page |
| `voice_call_transcripts` | call_id, segments_json (speaker, text, offsets), language, redacted | Separate table so transcripts can have their own access check and retention purge |
| `voice_call_qualifications` | call_id, lead_id, classification (HOT/WARM/COLD/NOT_INTERESTED/CALLBACK_REQUESTED/UNREACHABLE/INVALID_NUMBER), reasoning, purpose (INVESTMENT/SELF_USE), preferred_location, property_type, bedrooms, budget_min/max, financing, timeline, callback_at, requirements, opted_out | One per call |
| `voice_provider_usage` | call_id, source (ESTIMATED/PROVIDER), duration_sec, billable_sec, ai_cost, telephony_cost, tax, total, currency, raw_json | Estimated row written immediately; provider row when reported |
| `voice_webhook_events` | provider_type, provider_config_id, dedup_key, signature_valid, received_at, processed_at, status (RECEIVED/PROCESSED/FAILED/DEAD), attempts, last_error, payload (TEXT, redacted of secrets) | UNIQUE (provider_type, dedup_key) is the idempotency guard |
| `voice_jobs` | job_type (DIAL/POLL_STATUS/RETRY_WEBHOOK/CAMPAIGN_TICK), payload_json, run_at, status, attempts, locked_by, locked_until, last_error | The queue; DEAD status = dead-letter |
| `voice_lead_actions` | call_id, action_type (TASK_CREATED/APPOINTMENT_CREATED/LEAD_UPDATED/NOTIFIED), target_id | UNIQUE (call_id, action_type): prevents duplicate tasks/appointments when a webhook is replayed |

### 4.3 Compliance, notifications and existing tables
| Table | Notes |
|---|---|
| `voice_suppression_list` | tenant_id, phone_e164, reason (OPT_OUT/DND/INVALID/MANUAL), source_call_id; UNIQUE (tenant_id, phone_e164). Checked before every dial. |
| `voice_call_consents` | tenant_id, lead_id, phone_e164, consent_type, purpose, source, captured_at, expires_at, evidence |
| `voice_spend_limits` | tenant_id, daily_limit, monthly_limit, currency, action_on_breach (PAUSE/STOP) |
| `voice_audit_log` | tenant_id, user_id, action, entity_type, entity_id, at, details (no secrets, no transcript text) |
| `crm_notifications` | tenant_id, recipient_user_id (null = all admins), type, title, body, link, severity, read_at; channel interface for email/WhatsApp later |
| **`leads` (existing, additive only)** | add nullable `interest_level`, `ai_last_call_at`, `ai_call_count`, `do_not_call` (default false). Existing `status` pipeline untouched; a HOT call may move NEW → CONTACTED, never backwards. |

Existing Task (`entity_type='LEAD'`, `entity_id`) and Appointment are reused for follow-ups. Note: Appointment needs a `client_id` today; for AI-booked meetings with a lead I'll either convert lead → client (existing flow) or add a nullable `lead_id` to appointments. I'll pick in Phase 3 after checking the appointments UI.

---

## 5. Queue and calling flow

No queue infrastructure exists, so: **DB job queue + `@Scheduled` pollers**, using JPA pessimistic locks with `SKIP LOCKED` (Hibernate lock timeout hint `-2`), which works on Postgres and is safe with several app instances. No Redis/Kafka to operate.

Single call from a lead: `POST /api/tenant/voice/calls` → ComplianceGuard (suppression, consent, hours, spend cap) → duplicate guard (no active call for this lead in the last N minutes; UNIQUE idempotency key from the UI) → `voice_calls` row QUEUED + DIAL job → HTTP returns 202 immediately → worker calls adapter → webhooks update status → on completion: qualification → lead update → tasks/appointment → notification, all inside one transaction keyed by `voice_lead_actions`.

Campaign: start → leads snapshotted into `voice_campaign_leads` (the preview screen shows exactly this list before you press Start) → CAMPAIGN_TICK job fills free slots up to `max_concurrent_calls` (and the provider config's own limit) inside the calling window → retries via `next_attempt_at` → SpendGuard pauses the campaign when a cap is hit.

No Claude API call is made from a request thread; Phase 3 qualification (if the provider doesn't return structured analysis) runs in a worker job.

---

## 6. API surface (all under `/api/tenant/voice`, JWT, tenantId from token)

| Endpoint | Roles |
|---|---|
| `GET/POST/PUT/DELETE /providers` , `POST /providers/{id}/test` | TENANT_ADMIN |
| `GET /providers/types` (capabilities + VERIFIED/PENDING) | TENANT_ADMIN |
| `GET/POST/PUT /agents`, `/agents/{id}/versions`, `/prompt-templates` | TENANT_ADMIN |
| `GET/POST /campaigns`, `POST /campaigns/{id}/start|pause|resume|stop|schedule`, `GET /campaigns/{id}/preview`, `/results` | TENANT_ADMIN (create/run), AGENT (view own) |
| `POST /calls` (single lead), `GET /calls`, `GET /calls/{id}`, `POST /calls/{id}/terminate` | ADMIN, AGENT (own leads) |
| `GET /calls/{id}/transcript`, `/recording` | ADMIN, AGENT on own lead; VIEWER no |
| `GET /dashboard?from&to&campaignId` | ADMIN, VIEWER |
| `GET/PUT /costs`, `/spend-limits`, `GET /usage` | TENANT_ADMIN |
| `GET/POST /suppression` | TENANT_ADMIN |
| `GET /notifications`, `POST /notifications/{id}/read` | any tenant user |
| `POST /webhooks/{providerType}/{configId}` | public, signature-verified |

API docs: I'll add `springdoc-openapi` (Boot 3.5 compatible) so `/swagger-ui` documents these, plus a markdown API page in `docs/ai-calling-centre/`.

---

## 7. Secrets
No secret manager is in use today (everything is env vars). Provider keys therefore stay in env vars / your deployment's secret store, and the DB stores only the **name** of the variable (`credential_ref`, e.g. `VOICE_BOLNA_API_KEY`). The API never returns credentials (only "configured: yes/no"). If you later want admins to paste keys in the UI, I'll add AES-GCM encryption at rest with a master key from `VOICE_CREDENTIALS_MASTER_KEY`.

---

## 8. Frontend
New sidebar group "AI Calling Centre" (admins; agents see Calls only), pages under `src/pages/tenant/voice/`: Dashboard, Agents, Campaigns, Campaign Details (with lead preview), Call History, Call Details (timeline, transcript, recording player, qualification), Providers, Pricing & Usage, Conversation Logs. Same inline-style + CSS-variable approach as existing pages, with loading / empty / error / success states. A notifications bell in the existing layout. The tenant CRM has no lead details page today, so Phase 2 adds a lead details drawer opened from the Leads list, with the "AI Call" button and live call status (polling every 3s while a call is active).

---

## 9. Phases and file plan

**Phase 1 (done)**: branch `feature/ai-calling-centre`. Also added: a Providers & Pricing page in the CRM, `API.md`, `ENVIRONMENT.md`.
- `hr-auth-service/.../entity/UserRole.java`: delete the empty file so the build passes (separate commit).
- `voice/provider/VoiceProviderAdapter.java`, `voice/provider/model/*` (normalized models), `voice/provider/VoiceProviderRegistry.java`, `ProviderException`, `ProviderCapabilities`.
- `voice/provider/mock/MockVoiceProviderAdapter.java` + scenario simulator.
- `voice/provider/{bolna,sarvam,vapi,retell,gnani}/*Adapter.java`: skeletons that report capabilities and `PENDING`, no HTTP yet.
- `voice/config/VoiceProperties.java` (`voice.sandbox-enabled`, `voice.live-calls-authorized`, defaults).
- Entity/repo/service/controller/DTOs for `voice_provider_configs` and `voice_cost_configurations`; `012-create-voice-provider-tables.xml`.
- Method security on for tenant-service (`@EnableMethodSecurity`), used only by new controllers.
- Tests: registry, mock adapter scenarios, provider-config service, cost-config validation, `@SpringBootTest` for the provider endpoints (incl. 403 for non-admins, credentials never returned).
- Docs: this plan, `ENVIRONMENT.md`, `API.md` (provider research is in §3 above).

**Phase 2**: first real provider (your choice, see below) with Feign client, webhook translator + signature check; telephony config; `voice_calls`, events, webhook events, jobs tables; single-lead AI call + lead details drawer; webhook processing with dedup; call history pages.

**Phase 3**: agents + prompt templates + versions; qualification model; automatic lead/task/appointment updates with `voice_lead_actions` idempotency; notifications module + bell.

**Phase 4**: campaigns, preview, bulk select on Leads page, scheduler, retries, concurrency limits, pause/resume/stop.

**Phase 5**: cost engine (interval + rounding), spend caps with auto-pause, usage/expenditure dashboard, provider switching UI, analytics, retention purge job, hardening.

Each phase ends with `./mvnw test`, a check that the existing CRM screens still work, and a pause for your review.

---

## 10. Needs from you (now or by Phase 2)
1. OK on the plan, in particular: module inside `hr-tenant-service`, UUID ids, DB job queue.
2. Which provider to integrate first. My recommendation: **Bolna** (most complete public API docs, India telephony via Exotel/Vobiz documented) or **Sarvam** (strongest Hindi/Hinglish; API docs need one more read). Vapi has an India-number risk; Gnani needs their account team.
3. For Phase 2 testing with real calls: an API key for that provider, a registered caller number (140 or 1600 series as your telecom provider advises), a test phone number you own, and your explicit go-ahead before the first live call.

## 11. Phase 2 as built (Bolna + single-lead calls)

- **Tables** (Liquibase `014-create-voice-call-tables.xml`): `voice_calls`, `voice_call_events` (timeline), `voice_call_transcripts`, `voice_webhook_events` (unique `(provider_type, dedup_key)`), `voice_jobs` (queue, `DEAD` = dead-letter).
- **Queue**: `VoiceJobWorker` polls `voice_jobs` every second and claims each job with one conditional `UPDATE` (works on H2 and Postgres, safe with several instances). Retryable provider errors back off 5 s, 10 s, 20 s … up to 5 min, then `DEAD`. Jobs: `DIAL_CALL`, `POLL_CALL` (status fallback every 60 s, gives up after 180 min and closes the call as `STATUS_UNKNOWN`), `PROCESS_WEBHOOK` (retry when a webhook arrives before the call id is saved), `SANDBOX_DELIVER`.
- **No double dialling**: the dial job only acts on calls still `QUEUED`; a read timeout after `POST /call` is reported as `TIMEOUT_UNCERTAIN` and never retried (Bolna documents no idempotency key). The API takes an `Idempotency-Key` header; one active call per lead and a 60 s per-lead cooldown are enforced.
- **Status** only moves forward (`QUEUED → DIALING → RINGING → IN_PROGRESS → final`), so duplicate or out-of-order webhooks are harmless.
- **Bolna status mapping**: scheduled/queued/rescheduled/prepared → queued; initiated/ringing → ringing; in-progress/call-disconnected → in progress; completed; busy; no-answer; canceled/stopped → cancelled; failed/error/balance-low → failed; `termination_reason=invalid_number` → invalid number.
- **Cost**: the CRM's own estimate comes from the pricing table effective on the call date. Bolna's `total_cost` is stored only when the provider settings define `reported_cost_unit` (`CENTS` or `UNITS`) and `reported_cost_currency`, because the docs don't state the unit clearly.
- **Privacy**: phone numbers are masked in lists and logs, provider error text has digit runs removed, and a webhook's raw payload is deleted once applied.
- **Not in Phase 2** (Phase 3+): qualification rules, automatic lead updates, tasks/appointments, notifications, campaigns. The sandbox's "AI rating" is shown as preliminary and changes nothing on the lead.
