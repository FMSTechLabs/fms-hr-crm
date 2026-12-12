package com.fms.hr_crm.platform.controller;

import com.fms.hr_crm.common.client.platform.TenantLicenseResponse;
import com.fms.hr_crm.common.client.platform.TenantStatusResponse;
import com.fms.hr_crm.platform.util.TenantHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Internal endpoints called only by other services (not exposed through the gateway).
 * No JWT required — callers are trusted internal services.
 */
@RestController
@RequestMapping("/internal/tenants")
@RequiredArgsConstructor
@Slf4j
public class InternalTenantController {

    private final TenantHelper tenantHelper;

    /**
     * Returns the minimal status of a tenant so auth-service can decide
     * whether to allow or reject a login attempt.
     */
    @GetMapping("/{id}/status")
    public TenantStatusResponse getTenantStatus(@PathVariable UUID id) {
        log.debug("Internal status check for tenant id={}", id);
        var tenant = tenantHelper.findOrThrow(id);
        return new TenantStatusResponse(tenant.getId(), tenant.getStatus().name());
    }

    /**
     * Returns the licence limits of a tenant so tenant-service can refuse
     * new agents or viewers once the limit is reached.
     */
    @GetMapping("/{id}/license")
    public TenantLicenseResponse getTenantLicense(@PathVariable UUID id) {
        log.debug("Internal licence check for tenant id={}", id);
        var tenant = tenantHelper.findOrThrow(id);
        return new TenantLicenseResponse(tenant.getId(), tenant.getMaxRecruiters(), tenant.getMaxViewers());
    }
}
