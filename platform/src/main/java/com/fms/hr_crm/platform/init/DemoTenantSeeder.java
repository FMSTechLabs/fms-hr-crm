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

/**
 * Local development and tests only ({@code app.seed.demo-users=true}): creates the "Demo Agency" tenant, active,
 * with {@code admin@demo.local} (TENANT_ADMIN) and {@code recruiter@demo.local} (TENANT_AGENT), through the same
 * services the platform UI uses, so the demo users belong to a real tenant. Runs once on an empty platform schema,
 * after auth has seeded the platform owner, acting as that owner.
 */
@Component
@Order(200)
@Slf4j
public class DemoTenantSeeder implements ApplicationRunner {

    // Local-only demo credentials, listed in docs/FEATURES.md
    static final String OWNER_EMAIL = "owner@hrcrm.local";
    static final String DEMO_PASSWORD = "Admin123!";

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
        if (!enabled || tenantRepository.count() > 0) {
            return;
        }
        var previous = SecurityContextHolder.getContext().getAuthentication();
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                OWNER_EMAIL, null, List.of(new SimpleGrantedAuthority("ROLE_PLATFORM_ADMIN"))));
        try {
            seed();
        } finally {
            SecurityContextHolder.getContext().setAuthentication(previous);
        }
    }

    private void seed() {
        var tenant = tenantService.createTenant(new CreateTenantRequest("Demo Agency", TenantPlan.PROFESSIONAL,
                "admin@demo.local", "Tenant", "Admin", DEMO_PASSWORD), OWNER_EMAIL);
        tenantStatusService.activate(tenant.id(), OWNER_EMAIL);

        var agent = userAccountApi.registerUser(new RegisterUserRequest("recruiter@demo.local", DEMO_PASSWORD,
                "John", "Doe", "TENANT_AGENT", "TENANT", tenant.id(), tenant.name()));
        tenantUserApi.provisionTenantUser(new ProvisionTenantUserRequest(tenant.id(), agent.userId(),
                "recruiter@demo.local", "John", "Doe", "AGENT"));
        log.warn("Seeded demo tenant 'Demo Agency' ({}) with admin@demo.local and recruiter@demo.local "
                + "— for local development only", tenant.id());
    }
}
