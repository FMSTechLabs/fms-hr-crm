# Telemarketing and data protection controls

What the app does to help agencies follow the rules in India and Singapore, and what still needs legal review.
This is engineering documentation, **not legal advice**. Rules change; confirm each point with a lawyer before launch.

## What the app enforces

| Control | Where |
|---|---|
| Tenant isolation: each agency's data in its own schema, tenant taken from the login, never from the request | `docs/SAAS_ARCHITECTURE.md` §3, `TenantIsolationIntegrationTest` |
| Agency do-not-call list; a lead who opts out on a call is added automatically and AI calls to them are refused | `voice/compliance`, `CallOutcomeService` |
| Calling hours and days per agency, in the agency's time zone; default 09:00 to 21:00 | Calling rules page, `voice.compliance.*` |
| Permission to keep transcripts and recordings, and how long they are kept (daily purge) | Calling rules page, retention job |
| Live provider calls blocked until `voice.live-calls-authorized` is set per environment | `application-<env>.yaml` |
| AI lead scoring sends no name, phone number or email to Claude, and nothing is stored by the AI module | `LeadFactsBuilder`, `ai` module |
| Account, plan and settings changes are audited per agency; each lead, client and property keeps an activity timeline | `TenantAuditRecorder`, record timeline |
| Passwords never emailed or logged; secrets only in environment variables | `docs/ENVIRONMENTS.md` |

## India (TRAI TCCCPR 2018, amended 2025; DPDP Act 2023)

- **DND / NCPR preferences.** Subscribers block promotional calls by sector on their operator's registry. Since the
  2025 amendment, promotional calls must come from the `140` number series and service/transactional calls from
  the `1600` series, and calls to prospective customers count as promotional. Calls from `140` numbers are blocked
  for subscribers who opted out of that sector.
  - The app does **not** check the operator DND registry. That check, and using a registered `140` caller ID, is
    the job of the calling provider and the agency's telemarketer registration. **Needs review:** confirm Bolna
    (or any provider) handles registration, scrubbing and the right number series for each agency.
- **Calling hours.** The 09:00 to 21:00 default is a common industry practice. **Needs review:** confirm the hours
  that apply to real estate promotional calls and to AI/automated calls.
- **AI voice calls.** **Needs review:** whether the call must announce it is automated or recorded at the start
  (the provider's agent script controls this).
- **DPDP Act 2023.** Leads' personal data: purpose limitation, consent or legitimate use, deletion on request.
  The app has lead export (CSV) and retention for recordings and transcripts, but no delete for a single lead's
  data yet. **Needs work:** an erase-on-request action. **Needs review:** consent wording on
  agencies' lead forms, a grievance contact, data processing terms between us and each agency, and where data is
  stored (Neon Singapore region, so data leaves India).

## Singapore (PDPA, Do Not Call provisions)

- Before a marketing call to a Singapore number, the organisation must check it against the DNC Registry unless the
  person gave clear consent. PDPC currently states check results are valid for **30 days** (older material says 21;
  confirm on pdpc.gov.sg).
  - The app does **not** call the DNC Registry. **Needs work and review:** either integrate the registry check
    before campaign calls to `+65` numbers, or require agencies to upload numbers already checked, with the check
    date kept per lead.
- Calling line identity must not be hidden, and the caller must identify the organisation (provider script).
- PDPA consent, access and correction requests, and data breach notification within the PDPC deadlines:
  **needs a written process** (who handles requests, within how many days).

## Open items before selling to real agencies

1. Lawyer review of this page, the terms of service and the privacy policy (both still draft wording).
2. Provider confirmation on DND scrubbing, number series and call announcements.
3. Decide on Singapore DNC Registry integration.
4. Data processing agreement template for agencies.
