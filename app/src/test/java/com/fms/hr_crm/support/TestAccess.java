package com.fms.hr_crm.support;

import com.fms.hr_crm.auth.dto.ClientInfo;
import com.fms.hr_crm.auth.entity.User;
import com.fms.hr_crm.auth.entity.UserType;
import com.fms.hr_crm.auth.repository.UserRepository;
import com.fms.hr_crm.auth.service.JwtService;
import com.fms.hr_crm.auth.service.MembershipService;
import com.fms.hr_crm.auth.service.SessionService;
import com.fms.hr_crm.common.model.UserRole;
import com.fms.hr_crm.platform.model.entity.Tenant;
import com.fms.hr_crm.platform.model.entity.TenantPlan;
import com.fms.hr_crm.platform.model.entity.TenantStatus;
import com.fms.hr_crm.platform.repository.TenantRepository;
import com.fms.hr_crm.platform.service.TenantSchemaService;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

/**
 * Signs test users in the way the app does: a real user, tenant membership and login session behind every token,
 * so the per-request session check applies to tests too. Add with {@code @Import(TestAccess.class)}.
 * <p>
 * Tenants and users are created with fresh ids; use the ids this returns rather than random UUIDs.
 */
@TestComponent
public class TestAccess {

    private final TenantRepository tenantRepository;
    private final TenantSchemaService tenantSchemaService;
    private final UserRepository userRepository;
    private final MembershipService membershipService;
    private final SessionService sessionService;
    private final JwtService jwtService;
    private final TransactionTemplate transactions;

    public TestAccess(TenantRepository tenantRepository, TenantSchemaService tenantSchemaService, UserRepository userRepository,
                      MembershipService membershipService, SessionService sessionService,
                      JwtService jwtService, TransactionTemplate transactions) {
        this.tenantRepository = tenantRepository;
        this.tenantSchemaService = tenantSchemaService;
        this.userRepository = userRepository;
        this.membershipService = membershipService;
        this.sessionService = sessionService;
        this.jwtService = jwtService;
        this.transactions = transactions;
    }

    /** A signed-in user: the {@code Authorization} header value and ids. */
    public record TestLogin(String bearer, UUID userId, UUID tenantId, UUID sessionId) {}

    /** Creates an ACTIVE tenant with its own schema and returns its id. */
    public UUID newTenant() {
        var id = transactions.execute(status -> {
            var tenant = new Tenant();
            tenant.setName("Test tenant " + UUID.randomUUID());
            tenant.setPlan(TenantPlan.ENTERPRISE);
            tenant.setStatus(TenantStatus.ACTIVE);
            tenant.setAdminEmail("admin-" + UUID.randomUUID() + "@test.local");
            return tenantRepository.save(tenant).getId();
        });
        tenantSchemaService.createSchema(id);
        return id;
    }

    /** A tenant user with this role in this tenant (from {@link #newTenant()}), signed in. */
    public TestLogin tenantUser(String role, UUID tenantId) {
        return login(UserRole.valueOf(role), UserType.TENANT, tenantId);
    }

    /** A platform user with this role, signed in. */
    public TestLogin platformUser(String role) {
        return login(UserRole.valueOf(role), UserType.PLATFORM, null);
    }

    /** Shortcut: the bearer header of a new tenant user. */
    public String bearer(String role, UUID tenantId) {
        return tenantUser(role, tenantId).bearer();
    }

    private TestLogin login(UserRole role, UserType type, UUID tenantId) {
        return transactions.execute(status -> {
            var user = new User();
            user.setEmail(role.name().toLowerCase() + "-" + UUID.randomUUID() + "@test.local");
            user.setPassword("not-used-by-tests");
            user.setFirstName("Test");
            user.setLastName(role.name());
            user.setRole(role);
            user.setUserType(type);
            user.setTenantId(tenantId);
            var saved = userRepository.save(user);
            var membership = membershipService.ensureForUser(saved);
            var session = sessionService.open(saved, membership, ClientInfo.UNKNOWN);
            return new TestLogin("Bearer " + jwtService.generateToken(saved, session), saved.getId(), tenantId, session.getId());
        });
    }
}
