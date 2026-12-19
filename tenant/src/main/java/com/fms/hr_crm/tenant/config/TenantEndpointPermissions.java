package com.fms.hr_crm.tenant.config;

import com.fms.hr_crm.common.security.Permission;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;

import static com.fms.hr_crm.common.security.Permission.*;
import static org.springframework.http.HttpMethod.*;

/**
 * Which permission each tenant endpoint needs. Paths keep their old /admin, /agent and /viewer prefixes for the web
 * app; access now depends on permissions only. Record-level rules (whose leads) are applied in the services.
 */
final class TenantEndpointPermissions {

    private static final String ADMIN = "/api/tenant/admin";
    private static final String[] WORK = {"/api/tenant/agent", "/api/tenant/viewer"};

    private TenantEndpointPermissions() {
    }

    static void apply(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry auth) {
        // Everyone signed in to a tenant: their own access
        auth.requestMatchers(GET, "/api/tenant/me/**").authenticated();

        // Administration
        auth.requestMatchers(GET, ADMIN + "/dashboard").hasAuthority(REPORTS_VIEW.name());
        auth.requestMatchers(GET, ADMIN + "/users", ADMIN + "/users/**").hasAuthority(USERS_VIEW.name());
        auth.requestMatchers(POST, ADMIN + "/users/*/invitation/resend").hasAuthority(USERS_CREATE.name());
        auth.requestMatchers(DELETE, ADMIN + "/users/*/invitation").hasAuthority(USERS_CREATE.name());
        auth.requestMatchers(POST, ADMIN + "/users").hasAuthority(USERS_CREATE.name());
        auth.requestMatchers(PUT, ADMIN + "/users/**").hasAuthority(USERS_UPDATE.name());
        auth.requestMatchers(DELETE, ADMIN + "/users/*").hasAuthority(USERS_DELETE.name());
        auth.requestMatchers(ADMIN + "/roles", ADMIN + "/roles/**", ADMIN + "/permissions").hasAuthority(ROLES_MANAGE.name());
        auth.requestMatchers(GET, ADMIN + "/teams").hasAnyAuthority(TEAMS_MANAGE.name(), USERS_VIEW.name());
        auth.requestMatchers(ADMIN + "/teams", ADMIN + "/teams/**").hasAuthority(TEAMS_MANAGE.name());
        auth.requestMatchers(POST, ADMIN + "/leads/import").hasAuthority(LEADS_CREATE.name());
        auth.requestMatchers(GET, ADMIN + "/leads/export").hasAuthority(REPORTS_EXPORT.name());
        auth.requestMatchers(POST, ADMIN + "/leads/bulk-assign").hasAuthority(LEADS_ASSIGN.name());
        auth.requestMatchers(GET, ADMIN + "/leads/duplicates").hasAuthority(LEADS_VIEW.name());
        auth.requestMatchers(POST, ADMIN + "/leads/*/merge").hasAuthority(LEADS_DELETE.name());
        auth.requestMatchers(PATCH, ADMIN + "/leads/*/assign").hasAuthority(LEADS_ASSIGN.name());
        auth.requestMatchers(DELETE, ADMIN + "/leads/*").hasAuthority(LEADS_DELETE.name());
        auth.requestMatchers(GET, ADMIN + "/leads").hasAuthority(LEADS_VIEW.name());
        auth.requestMatchers(GET, ADMIN + "/clients").hasAuthority(CLIENTS_VIEW.name());
        auth.requestMatchers(GET, ADMIN + "/properties").hasAuthority(PROPERTIES_VIEW.name());
        auth.requestMatchers(GET, ADMIN + "/appointments").hasAuthority(APPOINTMENTS_VIEW.name());
        auth.requestMatchers(GET, ADMIN + "/deals").hasAuthority(DEALS_VIEW.name());
        auth.requestMatchers(GET, ADMIN + "/tasks").hasAuthority(TASKS_VIEW.name());
        auth.requestMatchers(GET, ADMIN + "/reports/*/export").hasAuthority(REPORTS_EXPORT.name());
        auth.requestMatchers(GET, ADMIN + "/reports", ADMIN + "/reports/*").hasAuthority(REPORTS_VIEW.name());
        auth.requestMatchers(GET, ADMIN + "/settings", ADMIN + "/settings/**").hasAuthority(COMPANY_SETTINGS_VIEW.name());
        auth.requestMatchers(ADMIN + "/settings", ADMIN + "/settings/**").hasAuthority(COMPANY_SETTINGS_MANAGE.name());
        auth.requestMatchers(ADMIN + "/**").denyAll();     // anything new here must be given a permission above

        // Daily work and read-only views
        for (var prefix : WORK) {
            auth.requestMatchers(GET, prefix + "/dashboard").hasAuthority(REPORTS_VIEW.name());
            auth.requestMatchers(POST, prefix + "/leads/*/ai-insight").hasAuthority(LEADS_UPDATE.name());
            resource(auth, prefix + "/leads", LEADS_VIEW, LEADS_CREATE, LEADS_UPDATE);
            resource(auth, prefix + "/clients", CLIENTS_VIEW, CLIENTS_MANAGE, CLIENTS_MANAGE);
            resource(auth, prefix + "/properties", PROPERTIES_VIEW, PROPERTIES_MANAGE, PROPERTIES_MANAGE);
            resource(auth, prefix + "/appointments", APPOINTMENTS_VIEW, APPOINTMENTS_MANAGE, APPOINTMENTS_MANAGE);
            resource(auth, prefix + "/tasks", TASKS_VIEW, TASKS_MANAGE, TASKS_MANAGE);
            resource(auth, prefix + "/deals", DEALS_VIEW, DEALS_MANAGE, DEALS_MANAGE);
            // notes and activity: the permission depends on the record type, checked in NoteService / RecordVisibility
            auth.requestMatchers(prefix + "/notes", prefix + "/notes/**").authenticated();
            auth.requestMatchers(GET, prefix + "/timeline").authenticated();
            auth.requestMatchers(GET, prefix + "/settings", prefix + "/settings/**").hasAuthority(COMPANY_SETTINGS_VIEW.name());
            auth.requestMatchers(prefix + "/**").denyAll();
        }

        // The customer's account area
        final String account = "/api/tenant/account";
        auth.requestMatchers(GET, account + "/overview").hasAuthority(BILLING_VIEW.name());
        auth.requestMatchers(GET, account + "/notification-settings").hasAuthority(COMPANY_SETTINGS_VIEW.name());
        auth.requestMatchers(PUT, account + "/notification-settings").hasAuthority(COMPANY_SETTINGS_MANAGE.name());
        auth.requestMatchers(account + "/requests", account + "/requests/**")
                .hasAnyAuthority(COMPANY_SETTINGS_MANAGE.name(), BILLING_VIEW.name());
        auth.requestMatchers(GET, account + "/audit").hasAuthority(COMPANY_SETTINGS_MANAGE.name());
        auth.requestMatchers(account + "/**").denyAll();

        // Billing: see with BILLING_VIEW, act with BILLING_MANAGE (cancel / resume: owners, checked in the service)
        final String billing = "/api/tenant/billing";
        auth.requestMatchers(GET, billing + "/overview", billing + "/usage", billing + "/invoices",
                billing + "/invoices/*/pdf")
                .hasAuthority(BILLING_VIEW.name());
        auth.requestMatchers(POST, billing + "/plan", billing + "/invoices/*/payments", billing + "/cancel",
                billing + "/resume").hasAuthority(BILLING_MANAGE.name());
        auth.requestMatchers(billing + "/**").denyAll();

        // Documents: the permission depends on the record type, checked in DocumentService
        auth.requestMatchers("/api/tenant/documents", "/api/tenant/documents/**").authenticated();

        // AI Calling Centre
        auth.requestMatchers(GET, "/api/tenant/voice/calls", "/api/tenant/voice/calls/**").hasAuthority(AI_CALLS_VIEW.name());
        auth.requestMatchers("/api/tenant/voice/calls", "/api/tenant/voice/calls/**").hasAuthority(AI_CALLS_CREATE.name());
        auth.requestMatchers("/api/tenant/voice/**").hasAuthority(AI_SETTINGS_MANAGE.name());
    }

    /** GET needs {@code view}; POST needs {@code create}; PUT, PATCH and DELETE need {@code change}. */
    private static void resource(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry auth,
                                 String path, Permission view, Permission create, Permission change) {
        auth.requestMatchers(GET, path, path + "/**").hasAuthority(view.name());
        auth.requestMatchers(POST, path, path + "/**").hasAuthority(create.name());
        for (HttpMethod method : new HttpMethod[] {PUT, PATCH, DELETE}) {
            auth.requestMatchers(method, path, path + "/**").hasAuthority(change.name());
        }
    }
}
