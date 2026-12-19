# Master engineering prompt: Transform FMS HR CRM into a production-ready multi-tenant SaaS platform

_Saved verbatim from vinay's request of 2026-12-15. This is the source requirement for `DEVELOPMENT_PLAN.md` at the repo root._

---

## 1. ROLE AND EXPECTATIONS

Act as a Principal Software Architect, Senior Java/Spring Boot Engineer, SaaS Product Architect, Database Architect, Security Engineer and Senior React Developer.

Your responsibility is to transform the existing FMS HR CRM application into a complete, production-ready, commercially deployable, multi-tenant SaaS platform.

This is an existing application. You must work with the current codebase, architecture, modules, database, frontend, authentication and integrations.

Do not start by creating a new application.

Do not rewrite existing working functionality unnecessarily.

Your primary objective is to evolve the existing application into a proper SaaS product that supports:

* Multiple independent customer organizations (tenants).
* Dedicated PostgreSQL schema for every tenant.
* Self-service customer registration.
* Tenant provisioning and lifecycle management.
* Email-based user invitation and activation.
* Subscription and billing management.
* Role-based and permission-based authorization.
* Tenant-level usage metering and licence enforcement.
* Automated notifications.
* Customer self-service administration.
* Platform-level administration and support.
* Security, auditability and operational reliability.
* Existing CRM and AI Calling Centre functionality.

You must implement actual working functionality, not merely create UI mockups or documentation.

## 2. UNDERSTAND THE EXISTING APPLICATION FIRST

Before modifying code, inspect the entire repository.

Read the following, where available:

* README.md
* FUNCTIONALITY.md
* MODULE_STRUCTURE.md
* docs/FEATURES.md
* docs/ENVIRONMENTS.md
* Database migrations and Liquibase changelogs.
* Maven module structure and dependencies.
* Spring Security configuration.
* JWT authentication and refresh token implementation.
* Existing auth, platform and tenant modules.
* Existing frontend routes, components and API integrations.
* Email implementation.
* Subscription and licence implementation.
* AI Calling Centre modules.
* Integration tests.
* Render deployment configuration.
* Environment variables and deployment documentation.

The current application is documented as:

Backend

* Java 17.
* Spring Boot 3.5.4.
* Maven modular monolith.
* PostgreSQL through Neon.
* Liquibase migrations.
* H2 for offline development.

Frontend

* React 19.
* Vite.
* TypeScript.
* Existing frontend application: hr-frontend.

Existing modules

* auth
* platform
* tenant
* lead
* common
* app

Existing business functionality

* Tenant management.
* User management.
* Teams.
* Leads.
* Clients.
* Properties.
* Appointments.
* Deals.
* Tasks.
* AI Calling Centre.
* Provider configurations.
* Call history.
* Subscription management.
* Licence management.
* Audit logs.

Existing AI Calling Centre provider abstraction supports Sandbox and Bolna, with other providers listed as planned.

Preserve these capabilities.

The current CRM is primarily a real estate agency CRM. The older recruitment module exists through APIs but does not currently have frontend screens. Do not expand the recruitment or HR functionality as part of this SaaS transformation unless necessary for compatibility.

### Mandatory initial assessment

Before implementation:

1. Understand the current architecture.
2. Map existing database tables to their modules.
3. Identify existing authentication and authorization flows.
4. Identify how tenant IDs are propagated.
5. Identify the current database schema strategy.
6. Identify all existing API endpoints and frontend pages.
7. Identify missing features and existing implementation defects.
8. Identify backward compatibility concerns.
9. Produce an implementation plan.

Do not assume the existing architecture already implements schema-per-tenant isolation.

The documented current database structure has schemas per module. The target architecture must support schemas per tenant.

Do not silently treat these two architectures as equivalent.

After producing the initial assessment, proceed with implementation. Do not stop after generating a gap analysis.

## 3. TARGET SAAS ARCHITECTURE

Implement a modular multi-tenant SaaS architecture while retaining the existing modular monolith.

Do not introduce microservices unnecessarily.

### 3.1 Target database architecture

Use PostgreSQL with the following logical architecture:

**Shared platform schemas**

platform

Contains:

* tenants
* tenant_status_history
* plans
* plan_features
* subscriptions
* subscription_history
* invoices
* payments
* payment_events
* licence_allocations
* tenant_usage
* platform_users
* platform_audit_logs
* support_tickets
* feature_flags

identity

Contains:

* users
* user_credentials
* refresh_tokens
* email_verifications
* password_reset_tokens
* user_sessions
* login_history
* global_identity_status

These schemas hold platform-wide data and global identity information.

**Tenant-specific schemas**

Every tenant must have an independent PostgreSQL schema.

Examples:

* tenant_10001
* tenant_10002
* tenant_10003

Each tenant schema must contain the tenant's own:

* tenant_memberships
* tenant_roles
* tenant_permissions
* teams
* offices
* leads
* clients
* properties
* appointments
* deals
* tasks
* notes
* AI call records
* AI provider configurations
* tenant settings
* notification preferences
* tenant-specific audit records
* other tenant-specific business records.

The precise mapping of existing tables must be established during the repository assessment.

Do not duplicate global identity credentials inside every tenant schema.

A global user identity may belong to multiple tenants in the future.

Use tenant membership to associate an identity with a tenant.

### 3.2 Tenant isolation

This is one of the most important requirements.

Implement reliable tenant schema isolation.

Requirements:

1. Resolve the authenticated user.
2. Resolve the active tenant membership.
3. Validate membership and account status.
4. Establish tenant context for the request.
5. Resolve the corresponding tenant schema using trusted platform data.
6. Execute database operations within that schema.
7. Clear tenant context after request/transaction completion.

Never accept a PostgreSQL schema name directly from the frontend.

Never trust tenant_id supplied by a request body or query parameter for authorization.

The active tenant must be authorized through the authenticated identity and membership.

Implement secure tenant context propagation.

Consider:

* Spring Security filters.
* TenantContext holder.
* Transaction management.
* Hibernate multi-tenancy or a safe equivalent.
* PostgreSQL schema selection.
* HikariCP connection pooling.
* ThreadLocal cleanup.
* Async processing.
* Scheduled jobs.
* Kafka consumers and webhook processing.

Pay particular attention to connection pooling.

A connection previously used by Tenant A must never accidentally execute Tenant B's queries using Tenant A's schema.

Schema switching must be transaction-safe and connection-safe.

Do not construct schema names from untrusted strings. Resolve validated schema identifiers from trusted platform records and use safe identifier handling.

Add automated tests proving that cross-tenant data access is impossible.

### 3.3 Tenant provisioning

When a new tenant is created:

1. Generate a unique tenant ID.
2. Generate a safe schema identifier.
3. Create the tenant record in the platform schema.
4. Create the PostgreSQL schema.
5. Execute all required tenant Liquibase migrations.
6. Create the initial tenant owner membership.
7. Initialize tenant settings.
8. Initialize default roles and permissions.
9. Initialize default CRM configuration.
10. Create the subscription or trial.
11. Create an invitation for the initial administrator.
12. Send an activation email.
13. Mark provisioning complete.

Implement provisioning states:

* PENDING
* PROVISIONING
* ACTIVE
* FAILED
* SUSPENDED
* DEACTIVATED
* DELETION_PENDING
* DELETED

Provisioning must be idempotent and recoverable.

If provisioning fails halfway, it must not leave an apparently active tenant with an incomplete database schema.

Implement safe retries and failure reporting.

Never delete existing tenant data automatically as part of a retry.

### 3.4 Liquibase

Implement tenant-aware Liquibase migration management.

Requirements:

* Separate platform and identity migrations from tenant migrations.
* Maintain tenant schema migration history.
* Apply tenant migrations during provisioning.
* Support migrating all existing tenants during deployments.
* Support newly created tenants using the latest migration version.
* Prevent two processes from migrating the same tenant simultaneously.
* Provide migration status visibility.
* Test upgrades against existing tenant data.

Do not run a migration across tenant schemas without recording its outcome.

## 4. GLOBAL USER IDENTITY AND USER LIFECYCLE

Implement a proper SaaS identity and account management system.

The existing implementation supports email/password login, JWT, refresh tokens and user creation.

Improve this instead of replacing it unnecessarily.

### 4.1 User model

Separate:

* Global identity.
* Authentication credentials.
* Tenant membership.
* Tenant role.
* User account status.

A user may potentially belong to multiple tenants.

A global identity should have:

* ID
* Email
* Normalized email
* Email verification status
* Password hash
* Account status
* Created date
* Last login
* Password changed date

A tenant membership should have:

* ID
* User ID
* Tenant ID
* Role
* Team
* Office
* Membership status
* Invitation status
* Created date
* Activated date

Avoid allowing duplicate active memberships for the same identity and tenant.

Use appropriate database constraints.

### 4.2 User creation

Support two ways of creating users:

**Platform administrator**

Can:

* Create a tenant.
* Create the first tenant owner.
* Invite platform staff.
* Add additional tenant administrators.
* View user status.
* Suspend or reactivate accounts.
* Trigger password resets.

**Tenant administrator**

Can:

* Invite new tenant users.
* Select role.
* Select team.
* Select office.
* Resend invitation.
* Revoke invitation.
* Deactivate users.
* Reactivate users.
* Change roles.
* Reassign teams.
* View user activity.

Tenant administrators must never create platform administrators.

Enforce this on the backend.

### 4.3 Email-based invitation and activation

Replace temporary-password email onboarding with secure invitation-based activation.

Required flow:

1. Administrator enters email and role.
2. System validates permissions and licence availability.
3. System creates a pending membership.
4. System generates a cryptographically secure random invitation token.
5. Store only the token hash.
6. Set an expiry date.
7. Send an invitation email.
8. User opens invitation URL.
9. Backend validates token.
10. User sets a password.
11. User verifies email if not already verified.
12. User accepts terms and privacy policy.
13. Membership becomes active.
14. Invitation token is invalidated.
15. User receives account activation confirmation.

Invitation requirements:

* Single use.
* Expiry configurable by platform.
* Secure random generation.
* Token hash storage.
* Revocation.
* Resend functionality.
* Duplicate invitation prevention.
* Rate limiting.
* Expired token handling.
* Audit logging.

Recommended default invitation expiry: 48 hours, configurable.

Never send plaintext passwords through email.

### 4.4 Password management

Implement:

* Forgot password.
* Password reset through email.
* Password strength validation.
* Password history where appropriate.
* Password change.
* Force password reset.
* Session revocation after password reset.
* Logout from all devices.
* Account lockout.
* Login attempt tracking.

Password reset tokens must be single-use and time-limited.

Do not reveal whether an email address exists through password-reset responses.

### 4.5 Account lifecycle

Support the following states:

* INVITED
* PENDING_VERIFICATION
* ACTIVE
* LOCKED
* SUSPENDED
* DEACTIVATED
* DELETED

Define the difference between deactivation, suspension and deletion.

Deactivating a tenant membership must not leave an active tenant login session.

A user who belongs to multiple tenants should only lose access to the membership that has been deactivated, unless the global identity itself is disabled.

Fix the existing defect where deleting a tenant user removes their profile but does not disable their login.

Implement soft deletion where required for audit and retention purposes.

## 5. AUTHENTICATION AND SESSION MANAGEMENT

Preserve existing JWT functionality.

Review and improve:

* Access tokens.
* Refresh token rotation.
* Refresh token revocation.
* Logout.
* Token validation.
* Token expiry.
* Account suspension checks.
* Tenant suspension checks.
* Membership validation.
* Multi-tenant membership selection.

JWT must not be treated as the only source of truth for current account and membership status.

Support immediate access revocation after:

* User deactivation.
* Membership removal.
* Tenant suspension.
* Password reset.
* Session revocation.

Avoid excessive database lookups by implementing a safe cache strategy if required.

Cache invalidation must be reliable.

For users belonging to multiple tenants, support selecting an active tenant and issuing an appropriately scoped session.

A user must never be able to change tenant context simply by editing the tenant ID in a frontend request.

Also implement:

* Rate limiting.
* Brute-force protection.
* Secure cookie or token storage strategy.
* CORS restrictions.
* Security headers.
* MFA-ready architecture.

Implement MFA using an authenticator application in a later stage if it would delay the core identity work, but design the identity model to support it.

## 6. PUBLIC SAAS REGISTRATION

Create a public registration experience.

Add:

* Landing page.
* Product information.
* Pricing page.
* Registration page.
* Login page.
* Email verification page.
* Account activation page.
* Password reset page.
* Terms and privacy acceptance.

**Registration flow**

Customer provides:

* Company name.
* Administrator full name.
* Business email.
* Mobile number.
* Country.
* Time zone.
* Currency.
* Password or activation preference.
* Selected subscription plan.

After registration:

1. Validate the request.
2. Check email uniqueness.
3. Create tenant in pending state.
4. Create tenant schema.
5. Apply migrations.
6. Initialize default data.
7. Create tenant owner identity/membership.
8. Create trial subscription.
9. Send verification and activation email.
10. Activate tenant once all required onboarding conditions are met.

Use an idempotent registration flow.

Prevent automated account creation abuse.

Provide clear error handling and recovery for partial provisioning failures.

Do not expose internal provisioning errors to public users.

## 7. TENANT LIFECYCLE MANAGEMENT

Expand the existing platform tenant management module.

Platform administrators should be able to:

* Create tenants manually.
* View all tenants.
* Search tenants.
* Filter by status.
* View tenant details.
* Edit tenant information.
* Activate tenants.
* Suspend tenants.
* Reactivate tenants.
* Deactivate tenants.
* View tenant users.
* View subscription.
* View usage.
* View licence allocation.
* View provisioning status.
* View audit history.
* Initiate controlled deletion.
* Export tenant information.

Implement tenant lifecycle independently of subscription lifecycle.

A tenant may be ACTIVE while its subscription is PAST_DUE.

A tenant may be SUSPENDED for security reasons regardless of subscription status.

Implement a clear policy for what happens to data when a tenant is suspended.

Suspension must block tenant application access without destroying customer data.

Tenant deletion must have:

* Confirmation.
* Authorization.
* Retention policy.
* Audit history.
* Data export opportunity.
* Safe asynchronous cleanup.
* Verification that the schema being deleted belongs to the intended tenant.

Never permanently delete a tenant simply because its subscription expires.

## 8. SUBSCRIPTION AND BILLING MANAGEMENT

Expand the existing plans and subscriptions implementation.

The current application already supports:

* STARTER
* PROFESSIONAL
* ENTERPRISE
* Trial subscriptions.
* Expiry dates.
* Renewal.
* Cancellation.
* Upgrade/downgrade APIs.
* Licence limits.

Preserve and extend this functionality.

### 8.1 Plans

Create configurable plans.

Each plan should support:

* Name.
* Description.
* Monthly price.
* Annual price.
* Currency.
* Trial duration.
* Maximum users.
* Maximum agents.
* Maximum viewers.
* Maximum teams.
* Maximum storage.
* AI calling minutes.
* Maximum calls.
* CRM feature access.
* Reporting access.
* API access.
* Support level.
* Feature flags.

Do not hardcode plan limits in controllers or React components.

Store plan configuration centrally.

### 8.2 Subscription states

Support:

* TRIAL
* ACTIVE
* PAST_DUE
* GRACE_PERIOD
* SUSPENDED
* CANCELLED
* EXPIRED

Implement valid state transitions.

Keep tenant lifecycle and subscription lifecycle independent.

### 8.3 Payment integration

Create a payment gateway abstraction.

Support a pluggable architecture so payment providers can be changed.

Implement:

* Checkout session creation.
* Payment confirmation.
* Payment webhook processing.
* Payment status.
* Failed payment handling.
* Refund handling.
* Recurring billing integration.
* Idempotent payment processing.
* Payment reconciliation.

Do not invent API credentials.

Use environment variables and provider sandbox credentials.

If credentials are unavailable, implement the provider interface, sandbox adapter, tests and configuration documentation. Clearly identify what needs real credentials before production.

Consider Stripe or another suitable payment provider, but keep the business layer independent of the provider.

### 8.4 Invoices

Implement:

* Invoice generation.
* Invoice number.
* Billing period.
* Customer details.
* Plan details.
* Tax calculation.
* Discounts.
* Subtotal.
* Total.
* Payment status.
* PDF generation.
* Invoice download.
* Email delivery.
* Invoice history.

Make tax configuration country-aware.

Do not assume one tax rate for all tenants.

### 8.5 Usage metering

Track usage per tenant:

* Active users.
* Leads.
* Properties.
* Storage.
* AI call minutes.
* AI call count.
* API requests where applicable.

Implement:

* Usage aggregation.
* Usage history.
* Plan limit validation.
* Usage warnings.
* Usage dashboard.
* Platform usage reports.

Avoid counting the same webhook or background event more than once.

Licence enforcement must be server-side.

Never rely on hiding a button in React to enforce plan limits.

### 8.6 Subscription enforcement

Define what happens when:

* Trial expires.
* Payment fails.
* Grace period expires.
* User limit is reached.
* AI calling quota is exhausted.
* Storage limit is reached.
* Subscription is cancelled.

Provide clear customer-facing messages.

Do not silently delete or modify customer records when limits are reached.

## 9. EMAIL AND NOTIFICATION MODULE

Create a dedicated notification module.

The current implementation already has a welcome email mechanism and SMTP support.

Build upon it.

Create provider-independent email interfaces.

Required components:

* EmailService.
* EmailProvider.
* EmailTemplateService.
* EmailQueue.
* EmailDeliveryTracker.
* NotificationPreferenceService.

Support HTML templates and plain-text alternatives.

**Email events**

Implement templates for:

Account emails

* Welcome email.
* User invitation.
* Email verification.
* Account activation.
* Password reset.
* Password changed.
* Login notification.
* Account locked.
* Account deactivated.

Subscription emails

* Trial started.
* Trial ending.
* Subscription activated.
* Payment successful.
* Payment failed.
* Invoice generated.
* Subscription renewed.
* Subscription expiring.
* Subscription cancelled.
* Tenant suspended.

CRM emails

* Lead assigned.
* Task assigned.
* Task overdue.
* Appointment reminder.
* Appointment rescheduled.
* AI call completed.
* AI call failure.

**Notification requirements**

* Background delivery.
* Retry on transient failure.
* Dead-letter handling.
* Delivery status.
* Failure tracking.
* Duplicate prevention.
* Configurable sender details.
* Tenant branding.
* Notification preferences.
* Localization-ready templates.

Email delivery must not block critical user or tenant creation transactions.

Use an outbox or reliable asynchronous event pattern so critical notifications are not lost if the application restarts.

Support email provider configuration through environment variables.

Do not expose SMTP credentials in the frontend.

## 10. ROLE-BASED ACCESS CONTROL AND PERMISSIONS

Expand the existing role system.

Current platform roles:

* PLATFORM_ADMIN
* PLATFORM_AGENT
* PLATFORM_VIEWER

Current tenant roles:

* TENANT_ADMIN
* TENANT_AGENT
* TENANT_VIEWER

Preserve backward compatibility.

Introduce granular permissions.

**Platform roles**

Recommended:

* SUPER_ADMIN
* PLATFORM_ADMIN
* PLATFORM_SUPPORT
* PLATFORM_FINANCE
* PLATFORM_VIEWER

**Tenant roles**

Recommended:

* TENANT_OWNER
* TENANT_ADMIN
* SALES_MANAGER
* SALES_AGENT
* FINANCE_USER
* TENANT_VIEWER

Create permission definitions for:

* USERS_VIEW
* USERS_CREATE
* USERS_UPDATE
* USERS_DELETE
* TEAMS_MANAGE
* LEADS_VIEW
* LEADS_CREATE
* LEADS_UPDATE
* LEADS_DELETE
* LEADS_ASSIGN
* CLIENTS_MANAGE
* PROPERTIES_MANAGE
* APPOINTMENTS_MANAGE
* DEALS_MANAGE
* TASKS_MANAGE
* REPORTS_VIEW
* REPORTS_EXPORT
* AI_CALLS_CREATE
* AI_CALLS_VIEW
* AI_SETTINGS_MANAGE
* BILLING_VIEW
* BILLING_MANAGE
* COMPANY_SETTINGS_MANAGE

Implement authorization at the backend.

Support:

* Default roles.
* Role-to-permission mapping.
* Custom tenant roles.
* Team-level restrictions.
* Office-level restrictions.
* Record-level access where applicable.

An agent should only access records permitted by their membership and data-access rules.

A viewer must never modify records through direct API calls.

Prevent removal or deactivation of the last active tenant owner without an ownership transfer.

## 11. CUSTOMER SELF-SERVICE PORTAL

Create a complete tenant administration experience.

The tenant administrator should not need platform support for normal operations.

Add a customer-facing account area.

**Customer account menu**

1. Company profile.
2. Users and invitations.
3. Teams.
4. Offices.
5. Roles and permissions.
6. Subscription.
7. Billing and invoices.
8. Usage and limits.
9. AI calling usage.
10. Notification settings.
11. Security settings.
12. Login sessions.
13. Audit history.
14. Data export.
15. Support requests.
16. Account cancellation.

**Tenant dashboard**

Display:

* Subscription plan.
* Subscription status.
* Trial expiry.
* Next billing date.
* Active users.
* Available user licences.
* Lead count.
* Property count.
* Storage usage.
* AI calling minutes.
* Usage against limits.
* Pending invitations.
* Failed payment notifications.

All values must come from real backend APIs.

Do not use hardcoded demo values.

## 12. PLATFORM ADMINISTRATION

Expand the existing platform back office.

Existing screens:

* Dashboard.
* Tenants.
* Subscriptions.
* Audit Logs.
* Support.

Enhance the platform dashboard with:

* Total tenants.
* Active tenants.
* Trial tenants.
* Suspended tenants.
* New tenants.
* Monthly recurring revenue.
* Annual recurring revenue.
* Active subscriptions.
* Past-due subscriptions.
* Churn.
* Total users.
* AI calling usage.
* Payment failures.
* Provisioning failures.

Implement appropriate date filters.

Add tenant details with tabs:

* Overview.
* Users.
* Subscription.
* Usage.
* Billing.
* Provisioning.
* Activity.
* Audit.
* Support.

**Support functionality**

Implement:

* Customer support tickets.
* Ticket status.
* Ticket priority.
* Assigned support agent.
* Internal notes.
* Customer responses.
* Attachments where appropriate.
* Support history.

Support staff should have limited permissions.

Implement controlled tenant impersonation only if needed.

Impersonation must:

* Require authorization.
* Display an obvious banner.
* Be time-limited.
* Be logged.
* Identify the support operator.
* Be revocable.
* Never expose passwords or secrets.

## 13. IMPROVE EXISTING CRM FUNCTIONALITY

Preserve existing working functionality and enhance it.

**Leads**

Implement:

* CSV import.
* CSV export.
* Bulk assignment.
* Duplicate detection.
* Lead merge.
* Configurable pipelines.
* Lead source analytics.
* Activity timeline.
* Lead history.
* Assignment notifications.

**Clients**

Implement:

* Client details.
* Lead conversion history.
* Communication history.
* Activity timeline.
* Linked appointments.
* Linked deals.
* Documents.

**Properties**

Implement:

* Property images.
* Document uploads.
* Availability history.
* Property search and filters.
* Location information.
* Property ownership history.

**Appointments**

Implement:

* Calendar view.
* Appointment reminders.
* Rescheduling notifications.
* Cancellation notifications.
* Calendar integration readiness.

**Deals**

Implement:

* Deal stages.
* Commission calculation.
* Commission reports.
* Deal history.
* Sales performance reports.
* Forecasting.

**Tasks**

Implement:

* Task reminders.
* Overdue notifications.
* Team assignment.
* Recurring tasks where appropriate.
* Task filters.

**Notes**

The existing Notes functionality is API-only.

Implement frontend screens and appropriate record-level permissions.

**Reports**

Add:

* Lead reports.
* Conversion reports.
* Agent performance.
* Team performance.
* Property reports.
* Appointment reports.
* Deal reports.
* Revenue and commission reports.

Support CSV and Excel export where appropriate.

## 14. AI CALLING CENTRE

Preserve the existing provider abstraction.

Do not rewrite the AI calling architecture.

Enhance the existing implementation.

Current functionality includes:

* Sandbox provider.
* Bolna provider adapter.
* Provider configurations.
* Pricing.
* Call queue.
* Call history.
* Webhooks.
* Retry handling.
* Dead-letter state.
* Call details.
* Recording and transcript links.

Implement the following missing capabilities.

**Phase 3**

* Call outcome automation.
* Lead status updates.
* Follow-up task creation.
* Call summary storage.
* Lead activity timeline.
* Call outcome reporting.

**Phase 4**

* Campaign management.
* Scheduled calling.
* Campaign audience selection.
* Campaign pause/resume.
* Campaign usage limits.
* Campaign analytics.

**Phase 5**

* In-app notifications.
* Email notifications.
* Advanced analytics.
* AI lead scoring.
* AI-driven follow-up recommendations.

**Compliance**

Implement:

* Call consent tracking.
* Do-not-call list.
* Calling time restrictions.
* Tenant-specific calling policies.
* Phone number validation.
* Call recording consent where applicable.
* Recording retention policy.
* Transcript access control.
* AI calling usage limits.
* Audit history.

Never assume consent merely because a lead exists in the CRM.

Validate the existing Bolna integration against a real sandbox/account when credentials are available.

Keep all API credentials in environment variables.

## 15. FILE AND DOCUMENT MANAGEMENT

Introduce a document storage abstraction.

Do not store large documents directly in PostgreSQL.

Use object storage.

Support:

* Property images.
* Client documents.
* Lead attachments.
* Deal documents.
* Company logos.
* Invoice PDFs.
* Other tenant attachments.

Requirements:

* Tenant-specific ownership.
* Secure upload authorization.
* File type validation.
* File size restrictions.
* Safe file names.
* Malware scanning integration readiness.
* Private object storage.
* Signed download URLs.
* Retention policy.
* Deletion handling.
* Storage usage tracking.

Keep storage providers interchangeable.

Do not assume a local filesystem is suitable for production.

## 16. SECURITY AND COMPLIANCE

Security must be treated as a core architectural requirement.

Review the existing Spring Security implementation.

Implement or verify:

* Password hashing using an appropriate modern password hashing algorithm.
* JWT validation.
* Refresh token rotation.
* Secure token storage.
* Invitation token hashing.
* Password reset token hashing.
* Authentication rate limiting.
* Brute-force protection.
* Authorization checks on all sensitive endpoints.
* Tenant schema isolation.
* SQL injection protection.
* XSS protection.
* CSRF review based on authentication strategy.
* CORS restrictions.
* Security headers.
* TLS.
* Secure file uploads.
* Secrets management.
* Sensitive field masking.
* Audit logging.
* Session invalidation.

Implement data export and deletion workflows.

Design data retention and consent management.

Assess Singapore PDPA requirements and the relevant privacy, marketing and telemarketing laws in other countries where the product operates.

Do not claim compliance simply because a feature exists. Provide documentation of implemented controls and outstanding legal or operational requirements.

## 17. AUDIT AND ACTIVITY TRACKING

Expand audit logging.

Record important actions:

* Login success.
* Login failure.
* Logout.
* Password reset.
* Account activation.
* User invitation.
* Invitation revocation.
* User creation.
* User deletion/deactivation.
* Role changes.
* Team changes.
* Subscription changes.
* Payment events.
* Tenant suspension.
* Tenant reactivation.
* Tenant configuration changes.
* AI provider configuration changes.
* Sensitive record access where justified.
* Support impersonation.
* Data export.
* Data deletion.

Each event should contain:

* Event ID.
* Tenant ID where applicable.
* Actor user ID.
* Action.
* Resource type.
* Resource ID.
* Timestamp.
* IP address where appropriate.
* User agent where appropriate.
* Relevant metadata.

Never store passwords, authentication tokens, API keys or other secrets in audit logs.

Prevent ordinary users from modifying audit records.

## 18. MONITORING AND RELIABILITY

Enhance production operations.

The existing application is deployed using Render and PostgreSQL/Neon.

Preserve the current deployment approach initially.

Implement:

* Health endpoint.
* Readiness endpoint.
* Liveness endpoint.
* Database connectivity checks.
* Structured JSON logging.
* Request correlation IDs.
* Centralized exception handling.
* Error tracking integration readiness.
* Background job monitoring.
* Queue monitoring.
* Failed job tracking.
* Database connection monitoring.
* Application metrics.
* Tenant provisioning metrics.
* Email delivery metrics.
* Payment webhook metrics.
* AI call metrics.

Ensure background processing survives application restarts.

Use database-backed queues or another durable approach for critical jobs.

Review graceful shutdown behaviour.

Never silently lose:

* Invitations.
* Payment events.
* Subscription renewals.
* AI call jobs.
* Critical notifications.

Implement appropriate idempotency.

## 19. FRONTEND IMPLEMENTATION

Maintain the existing React 19, Vite and TypeScript application.

Do not introduce a completely different frontend framework.

Improve the existing UI.

**Public pages**

* Landing page.
* Features.
* Pricing.
* Registration.
* Login.
* Email verification.
* Account activation.
* Forgot password.
* Reset password.
* Terms.
* Privacy policy.

**Platform pages**

* Platform dashboard.
* Tenants.
* Tenant details.
* Provisioning status.
* Subscriptions.
* Plans.
* Billing.
* Payments.
* Invoices.
* Users.
* Audit logs.
* Support.
* Feature flags.
* Platform settings.

**Tenant pages**

* CRM dashboard.
* Leads.
* Clients.
* Properties.
* Appointments.
* Deals.
* Tasks.
* Notes.
* Reports.
* Users.
* Invitations.
* Teams.
* Offices.
* Roles and permissions.
* Company settings.
* Subscription.
* Billing.
* Usage.
* AI Calling Centre.
* Security.
* Notifications.
* Support.

**UX requirements**

* Consistent design system.
* Responsive layouts.
* Proper loading states.
* Empty states.
* Error states.
* Success messages.
* Confirmation dialogs.
* Pagination.
* Search.
* Filters.
* Accessible forms.
* Form validation.
* Role-based navigation.
* Permission-aware actions.

Frontend authorization is for user experience only.

The backend must independently validate every operation.

Do not hardcode subscription limits, tenant IDs, roles or permissions.

Use the authenticated session and backend APIs.

## 20. API DESIGN

Review existing endpoints before adding new ones.

Maintain backward compatibility where practical.

Follow existing REST conventions.

Create clear APIs for:

**Authentication**

* Register.
* Login.
* Logout.
* Refresh.
* Verify email.
* Accept invitation.
* Resend invitation.
* Revoke invitation.
* Forgot password.
* Reset password.
* Change password.
* Switch tenant.
* Revoke sessions.

**Platform**

* Tenant CRUD.
* Tenant provisioning.
* Tenant activation.
* Tenant suspension.
* Tenant deletion workflow.
* Plans.
* Subscriptions.
* Payments.
* Invoices.
* Usage.
* Platform users.
* Support.

**Tenant**

* User management.
* Invitation management.
* Team management.
* Office management.
* Role management.
* Permission management.
* Company settings.
* CRM.
* Reports.
* Notifications.
* Documents.
* Audit history.

Use consistent:

* HTTP status codes.
* Validation responses.
* Error structures.
* Pagination.
* Sorting.
* Filtering.
* API documentation.

Implement OpenAPI/Swagger documentation for all new APIs.

Do not expose internal database schema names or sensitive provisioning details in public API responses.

## 21. TESTING STRATEGY

Do not consider implementation complete without tests.

Use the existing test framework and conventions.

**Authentication tests**

Test:

* Valid login.
* Invalid login.
* Suspended user.
* Inactive user.
* Expired token.
* Refresh token rotation.
* Logout.
* Password reset.
* Invitation acceptance.
* Invitation expiration.
* Duplicate invitation.
* Email verification.
* Session revocation.

**Multi-tenancy tests**

These are mandatory.

Create at least two tenants.

Test:

1. Tenant A can access its own records.
2. Tenant B can access its own records.
3. Tenant A cannot read Tenant B records.
4. Tenant A cannot update Tenant B records.
5. Tenant A cannot delete Tenant B records.
6. Changing tenant ID in a request does not grant access.
7. Changing schema name in a request does not grant access.
8. Concurrent requests cannot leak schemas.
9. Connection pool reuse cannot leak tenant context.
10. Background jobs execute using the correct tenant.
11. Tenant suspension blocks access.
12. Membership deactivation blocks access.
13. A user belonging to multiple tenants can only access authorized memberships.

**Provisioning tests**

* Successful tenant provisioning.
* Schema creation.
* Migration execution.
* Duplicate provisioning prevention.
* Provisioning retry.
* Partial failure recovery.
* Invalid tenant configuration.
* Migration failure handling.

**Billing tests**

* Trial creation.
* Subscription activation.
* Payment success.
* Payment failure.
* Duplicate webhook.
* Renewal.
* Grace period.
* Subscription expiration.
* Upgrade.
* Downgrade.
* Cancellation.
* Licence enforcement.
* Usage limit enforcement.

**Email tests**

* Invitation email.
* Verification email.
* Password reset email.
* Payment email.
* Duplicate event handling.
* Delivery failure.
* Retry.
* Dead-letter processing.

**Frontend tests**

Test:

* Registration.
* Login.
* Invitation acceptance.
* User administration.
* Role-based navigation.
* Subscription pages.
* Usage pages.
* Error states.
* Form validation.

Add integration tests for important end-to-end flows.

## 22. MIGRATION AND BACKWARD COMPATIBILITY

This is an existing application with existing tables and data.

Do not destroy the existing database.

Do not drop or recreate production schemas as part of a normal deployment.

Develop a migration strategy.

Steps:

1. Inspect current platform, auth and tenant schemas.
2. Identify global and tenant-specific tables.
3. Map existing tenant records.
4. Design the target schema.
5. Create additive migrations.
6. Migrate existing data safely.
7. Validate record counts and relationships.
8. Validate tenant isolation.
9. Validate authentication.
10. Document rollback and recovery procedures.

The existing application currently uses module-level database schemas.

Develop a safe transition to tenant-specific schemas.

Do not simply rename the existing schemas.

Ensure every existing tenant's data remains associated with the correct tenant.

Use a staged migration strategy with backups and verification.

If a production-safe automatic migration cannot be completed without risk, provide a separate migration utility and explicit operational instructions.

Keep H2 development support working where reasonably possible, but PostgreSQL must be the authoritative target for schema-per-tenant integration testing.

## 23. IMPLEMENTATION APPROACH

Implement the application in controlled phases.

Do not attempt a massive unreviewed rewrite.

**Phase 0 – Repository assessment**

Deliver:

* Existing architecture report.
* Existing database schema report.
* Existing endpoint inventory.
* Existing frontend page inventory.
* Existing security assessment.
* SaaS gap assessment.
* Target architecture.
* Migration plan.
* Implementation backlog.

Then continue to Phase 1.

**Phase 1 – Multi-tenant foundation**

Implement:

* Platform and identity schema separation.
* Tenant schema management.
* Tenant context resolution.
* Tenant-specific migrations.
* Connection isolation.
* Tenant provisioning.
* Global identity and tenant membership.
* Multi-tenant security tests.

This phase is foundational. Do not build billing on an unsafe tenancy architecture.

**Phase 2 – User lifecycle**

Implement:

* User invitation.
* Email activation.
* Email verification.
* Password reset.
* User management.
* Membership management.
* Account lifecycle.
* Session management.
* Login history.
* Role and permission enhancements.

**Phase 3 – Tenant self-service**

Implement:

* Public registration.
* Tenant onboarding.
* Tenant settings.
* Customer account dashboard.
* User administration.
* Subscription visibility.
* Usage dashboard.
* Support requests.

**Phase 4 – Subscription and billing**

Implement:

* Configurable plans.
* Subscription lifecycle.
* Payment abstraction.
* Sandbox payment provider.
* Real payment provider adapter when credentials are available.
* Webhooks.
* Invoices.
* Usage metering.
* Licence enforcement.
* Renewal and cancellation.

**Phase 5 – Notifications and CRM enhancement**

Implement:

* Notification module.
* Email templates.
* Durable notification queue.
* CRM activity timeline.
* Import/export.
* Reports.
* Reminders.
* Document management.

**Phase 6 – AI Calling Centre completion**

Implement:

* Live provider validation.
* Consent.
* Call outcomes.
* Follow-up tasks.
* Campaigns.
* Notifications.
* Usage reporting.

**Phase 7 – Production hardening**

Implement:

* Security review.
* Monitoring.
* Backups.
* Restore testing.
* Performance testing.
* Penetration testing readiness.
* Deployment improvements.
* Production documentation.

## 24. DEVELOPMENT RULES

These rules are mandatory.

1. Inspect before modifying.
2. Preserve existing working functionality.
3. Follow existing coding conventions.
4. Use the existing Maven module architecture.
5. Avoid unnecessary microservices.
6. Do not duplicate business logic.
7. Keep controllers thin.
8. Keep business logic in services.
9. Use interfaces for external integrations.
10. Use Liquibase for schema changes.
11. Never hardcode credentials.
12. Never hardcode tenant schema names.
13. Never trust frontend authorization.
14. Never trust request-supplied tenant IDs.
15. Never send passwords in email.
16. Never expose secrets in logs.
17. Use transactions appropriately.
18. Make asynchronous operations idempotent.
19. Handle partial failures.
20. Add tests with every significant feature.
21. Update API documentation.
22. Update frontend documentation.
23. Update environment configuration documentation.
24. Do not remove an existing API without assessing its consumers.
25. Do not introduce unnecessary dependencies.
26. Do not disable tests to make a build pass.
27. Do not suppress exceptions or silently ignore failures.
28. Do not claim a feature is implemented if only its interface exists.
29. Do not use mock data in production screens.
30. Do not run destructive operations against production databases.

If an external integration needs credentials, build the abstraction and sandbox implementation, document the required credentials and clearly identify what remains unverified.

## 25. DEFINITION OF DONE

The application should be considered a functional SaaS platform only when the following end-to-end scenario works.

**Scenario A: New customer registration**

1. A customer opens the public website.
2. Selects a subscription plan.
3. Registers a new agency.
4. The backend creates a tenant.
5. A dedicated PostgreSQL schema is provisioned.
6. Tenant migrations execute successfully.
7. Default tenant data is initialized.
8. An initial tenant owner is created.
9. An activation email is sent.
10. The owner activates the account.
11. The owner logs in.
12. The owner sees their tenant dashboard.
13. The owner can manage company settings.

**Scenario B: Invite an employee**

1. Tenant owner opens Users.
2. Clicks Invite User.
3. Enters employee email.
4. Selects Sales Agent.
5. Selects a team.
6. System validates licence availability.
7. Invitation email is sent.
8. Employee opens the link.
9. Employee verifies email.
10. Employee sets password.
11. Employee activates the account.
12. Employee logs in.
13. Employee sees only permitted CRM records.

**Scenario C: Tenant isolation**

1. Create Tenant A.
2. Create Tenant B.
3. Create users in both.
4. Create leads in both.
5. Authenticate as Tenant A.
6. Attempt to access Tenant B data.
7. Backend rejects the request.
8. Repeat with direct API calls.
9. Repeat with concurrent requests.
10. Verify that no data is leaked.

**Scenario D: Subscription and billing**

1. Customer starts a trial.
2. Customer views plan limits.
3. Customer upgrades subscription.
4. Customer completes payment.
5. Payment webhook is processed.
6. Subscription becomes active.
7. Invoice is generated.
8. Invoice is emailed.
9. Usage is tracked.
10. Limits are enforced.
11. Failed payments trigger notifications.
12. Expired subscriptions follow the configured grace-period policy.

**Scenario E: Customer self-service**

Tenant owner should be able to:

* Invite employees.
* Change roles.
* Deactivate employees.
* Manage teams.
* View usage.
* Upgrade subscriptions.
* View invoices.
* Update company settings.
* View notifications.
* Submit support requests.
* Export tenant data.
* Request account cancellation.

These scenarios must be covered by automated integration tests where practical.

## 26. FINAL DELIVERABLES

When the implementation is complete, provide:

1. Updated application source code.
2. Database migrations.
3. Tenant provisioning implementation.
4. Authentication and identity improvements.
5. User invitation and activation workflow.
6. Notification module.
7. Subscription and billing implementation.
8. Updated platform administration UI.
9. Updated tenant administration UI.
10. Updated customer self-service experience.
11. API documentation.
12. Updated environment variables documentation.
13. Deployment instructions for Render.
14. Database migration instructions.
15. Backup and recovery instructions.
16. Security documentation.
17. Automated unit and integration tests.
18. Test execution report.
19. Outstanding issues and external credentials required.
20. Updated FUNCTIONALITY.md documenting what is actually implemented.

Create a new document: `docs/SAAS_ARCHITECTURE.md`

It must document:

* System architecture.
* Tenant isolation.
* Database schema strategy.
* Identity architecture.
* Tenant provisioning.
* Authentication.
* Subscription lifecycle.
* Billing architecture.
* Notifications.
* Security.
* Deployment.
* Operational procedures.

Create: `docs/SAAS_IMPLEMENTATION_STATUS.md`

Track each requirement as:

* NOT_STARTED
* IN_PROGRESS
* IMPLEMENTED
* TESTED
* BLOCKED

Do not mark a requirement TESTED without actual test evidence.

## 27. EXECUTION INSTRUCTIONS

Start by inspecting the complete repository.

First report:

1. What is already implemented.
2. What needs modification.
3. What needs to be newly developed.
4. What database changes are required.
5. What architectural risks exist.
6. Which implementation phase should start first.

Then begin implementation.

Do not just return a high-level plan.

Work directly in the existing repository.

Implement features incrementally.

After each phase:

* Compile the backend.
* Run relevant unit tests.
* Run relevant integration tests.
* Build the frontend.
* Fix regressions.
* Update documentation.
* Update implementation status.

Do not proceed by hiding failing tests or weakening security checks.

If the implementation is too large for one execution session, complete a coherent phase, document the exact remaining work and continue from the implementation status document in the next session.

Maintain backward compatibility wherever possible.

Make sensible engineering decisions without repeatedly asking for approval on routine implementation details.

For high-risk decisions involving production data deletion, irreversible migrations, real payment transactions or external live calling, do not execute destructive or live operations without explicit authorization.

## FINAL PRODUCT VISION

The final result should be a SaaS platform where:

* A customer can register without contacting the platform administrator.
* A tenant is provisioned automatically with its own PostgreSQL schema.
* The tenant owner activates their account through email.
* The tenant owner invites and manages employees.
* Every tenant's data remains isolated.
* Customers can subscribe and pay online.
* Subscription limits are enforced automatically.
* Invoices and notifications are generated automatically.
* Customers can administer their organization independently.
* The platform administrator can manage all tenants, subscriptions, billing and support.
* The existing Real Estate CRM remains fully functional.
* AI Calling Centre functionality continues working and can be extended.
* The application can support an increasing number of tenants without requiring manual database provisioning or customer onboarding.

The objective is not simply to add multi-tenancy to a CRM. The objective is to turn the existing FMS HR CRM application into a complete, secure, scalable and commercially sellable SaaS product.
