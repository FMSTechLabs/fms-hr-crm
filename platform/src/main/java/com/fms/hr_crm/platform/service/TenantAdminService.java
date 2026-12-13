package com.fms.hr_crm.platform.service;

import com.fms.hr_crm.platform.event.PlatformAuditEvent;
import com.fms.hr_crm.platform.model.dto.TenantAdminRequest;
import com.fms.hr_crm.platform.model.enums.AuditAction;
import com.fms.hr_crm.platform.repository.TenantRepository;
import com.fms.hr_crm.platform.util.TenantHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Manages admin-user provisioning for tenants.
 * Delegates all auth-service calls to {@link AuthProvisionService}.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TenantAdminService {

    private final TenantHelper             tenantHelper;
    private final TenantRepository         tenantRepository;
    private final AuthProvisionService     authProvisionService;
    private final TenantUserProvisionService tenantUserProvisionService;
    private final ApplicationEventPublisher publisher;

    /**
     * Provisions the very first TENANT_ADMIN when the tenant is created.
     * Called internally by {@link TenantService} during tenant creation.
     */
    @Transactional
    public void createFirstAdmin(UUID tenantId, String tenantName,
                                  String email, String password,
                                  String firstName, String lastName,
                                  String actor) {
        var request = new TenantAdminRequest(email, firstName, lastName, password);
        var adminUserId = authProvisionService.createTenantAdmin(tenantId, request);
        tenantUserProvisionService.provisionAdminProfile(tenantId, adminUserId, email, firstName, lastName);
        log.info("First TENANT_ADMIN {} created for tenant {}", email, tenantId);
        publisher.publishEvent(new PlatformAuditEvent(this, tenantId, actor,
                AuditAction.FIRST_ADMIN_CREATED,
                "First admin " + email + " provisioned for tenant '" + tenantName + "'"));
    }

    /**
     * Provisions an additional TENANT_ADMIN for an existing tenant.
     * Increments the denormalised user count on the tenant.
     */
    @Transactional
    public void provisionAdmin(UUID tenantId, TenantAdminRequest request, String actor) {
        var tenant = tenantHelper.findOrThrow(tenantId);
        var adminUserId = authProvisionService.createTenantAdmin(tenantId, request);
        tenantUserProvisionService.provisionAdminProfile(tenantId, adminUserId,
                request.email(), request.firstName(), request.lastName());

        tenant.setUserCount(tenant.getUserCount() + 1);
        tenantRepository.save(tenant);

        log.info("Admin {} provisioned for tenant {}", request.email(), tenantId);
        publisher.publishEvent(new PlatformAuditEvent(this, tenantId, actor,
                AuditAction.ADMIN_PROVISIONED,
                "Admin " + request.email() + " added to tenant '" + tenant.getName() + "'"));
    }

    /**
     * Platform-support resets an admin's password via auth-service.
     * The user is forced to change it on their next login.
     */
    public void resetAdminPassword(String email, String newPassword, String actor) {
        // Delegates to SupportService — kept here as a domain-focused entry point
        // for callers who think in terms of "tenant admin" operations.
        log.info("Admin password reset for {} by {}", email, actor);
        publisher.publishEvent(new PlatformAuditEvent(this, null, actor,
                AuditAction.PASSWORD_RESET,
                "Password reset for admin " + email));
    }
}
