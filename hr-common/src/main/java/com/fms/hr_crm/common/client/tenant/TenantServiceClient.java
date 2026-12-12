package com.fms.hr_crm.common.client.tenant;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * Feign client for hr-tenant-service internal endpoints.
 * Used by platform-service to create the tenant profile of users it provisions.
 */
@FeignClient(name = "hr-tenant-service", url = "${services.tenant-service.url:http://localhost:8088}")
public interface TenantServiceClient {

    @PostMapping("/internal/tenant-users")
    void provisionTenantUser(@RequestBody ProvisionTenantUserRequest request);
}
