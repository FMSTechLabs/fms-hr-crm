package com.fms.hr_crm.platform.init;

import com.fms.hr_crm.common.api.auth.RegisterUserRequest;
import com.fms.hr_crm.common.api.auth.UserAccountApi;
import com.fms.hr_crm.common.api.tenant.ProvisionTenantUserRequest;
import com.fms.hr_crm.common.api.tenant.TenantUserApi;
import com.fms.hr_crm.platform.model.dto.CreateTenantRequest;
import com.fms.hr_crm.platform.model.entity.TenantPlan;
import com.fms.hr_crm.platform.repository.TenantRepository;
import com.fms.hr_crm.platform.service.TenantService;
import com.fms.hr_crm.platform.service.TenantStatusService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * Local development and tests only ({@code app.seed.demo-users=true}): creates the "Demo Agency" tenant, active,
 * with {@code admin@demo.local} (TENANT_ADMIN) and {@code recruiter@demo.local} (TENANT_AGENT), through the same
 * services the platform UI uses, so the demo users belong to a real tenant. Runs once on an empty platform schema,
 * after auth has seeded the platform owner, acting as that owner.
 * <p>
 * When the demo tenant already exists (a database seeded before tenant data moved into each tenant's schema), it
 * re-seeds the demo users' profiles into the tenant's own schema instead; that is idempotent.
 */
@Component
@Order(200)
@Slf4j
public class DemoTenantSeeder implements ApplicationRunner {

    // Local-only demo credentials, listed in docs/FEATURES.md
    static final String OWNER_EMAIL = "owner@hrcrm.local";
    static final String DEMO_PASSWORD = "Admin123!";
    static final String DEMO_TENANT = "Demo Agency";

    private final boolean enabled;
    private final TenantRepository tenantRepository;
    private final TenantService tenantService;
    private final TenantStatusService tenantStatusService;
    private final UserAccountApi userAccountApi;
    private final TenantUserApi tenantUserApi;

    public DemoTenantSeeder(@Value("${app.seed.demo-users:false}") boolean enabled,
                            TenantRepository tenantRepository, TenantService tenantService,
                            TenantStatusService tenantStatusService, UserAccountApi userAccountApi,
                            TenantUserApi tenantUserApi) {
        this.enabled = enabled;
        this.tenantRepository = tenantRepository;
        this.tenantService = tenantService;
        this.tenantStatusService = tenantStatusService;
        this.userAccountApi = userAccountApi;
        this.tenantUserApi = tenantUserApi;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!enabled) {
            return;
        }
        var firstStart = tenantRepository.count() == 0;
        if (!firstStart && tenantRepository.findByName(DEMO_TENANT).isEmpty()) {
            return;
        }
        var previous = SecurityContextHolder.getContext().getAuthentication();
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                OWNER_EMAIL, null, List.of(new SimpleGrantedAuthority("ROLE_PLATFORM_ADMIN"))));
        try {
            if (firstStart) {
                seed();
            } else {
                reseedProfiles();
            }
        } finally {
            SecurityContextHolder.getContext().setAuthentication(previous);
        }
    }

    private void seed() {
        var tenant = tenantService.createTenant(new CreateTenantRequest(DEMO_TENANT, TenantPlan.PROFESSIONAL,
                "admin@demo.local", "Tenant", "Admin"), OWNER_EMAIL);
        tenantStatusService.activate(tenant.id(), OWNER_EMAIL);
        var adminId = userAccountApi.findUserIdByEmail("admin@demo.local").orElseThrow();
        userAccountApi.acceptInvitationForSeed(adminId, DEMO_PASSWORD);

        var agent = userAccountApi.registerUser(new RegisterUserRequest("recruiter@demo.local", DEMO_PASSWORD,
                "John", "Doe", "TENANT_AGENT", "TENANT", tenant.id(), tenant.name()));
        tenantUserApi.provisionTenantUser(new ProvisionTenantUserRequest(tenant.id(), agent.userId(),
                "recruiter@demo.local", "John", "Doe", "AGENT", false));
        log.warn("Seeded demo tenant 'Demo Agency' ({}) with admin@demo.local and recruiter@demo.local "
                + "— for local development only", tenant.id());
    }

    private void reseedProfiles() {
        var tenantId = tenantRepository.findByName(DEMO_TENANT).orElseThrow().getId();
        reseedProfile(tenantId, "admin@demo.local", "Tenant", "Admin", "ADMIN");
        reseedProfile(tenantId, "recruiter@demo.local", "John", "Doe", "AGENT");
    }

    private void reseedProfile(UUID tenantId, String email, String firstName, String lastName, String role) {
        try {
            userAccountApi.findUserIdByEmail(email).ifPresent(userId -> tenantUserApi.provisionTenantUser(
                    new ProvisionTenantUserRequest(tenantId, userId, email, firstName, lastName, role, false)));
        } catch (RuntimeException e) {
            log.warn("Could not re-seed the demo profile of {}: {}", email, e.getMessage());
        }
    }
}
