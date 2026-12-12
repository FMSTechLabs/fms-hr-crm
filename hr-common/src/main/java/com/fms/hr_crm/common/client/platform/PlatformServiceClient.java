package com.fms.hr_crm.common.client.platform;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.UUID;

/**
 * Feign client for calling hr-platform-service internal endpoints.
 * Used by auth-service to check tenant status before allowing login,
 * and by tenant-service to read licence limits.
 */
@FeignClient(name = "platform-service", url = "${services.platform-service.url:http://localhost:8087}")
public interface PlatformServiceClient {

    @GetMapping("/internal/tenants/{id}/status")
    TenantStatusResponse getTenantStatus(@PathVariable("id") UUID tenantId);

    /** Licence limits (max recruiters / viewers) used by tenant-service when adding users. */
    @GetMapping("/internal/tenants/{id}/license")
    TenantLicenseResponse getTenantLicense(@PathVariable("id") UUID tenantId);
}
