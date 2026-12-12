package com.fms.hr_crm.tenant.controller;

import com.fms.hr_crm.common.client.tenant.ProvisionTenantUserRequest;
import com.fms.hr_crm.tenant.service.UserManagementService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/**
 * Service-to-service endpoints. Not routed by the gateway (it only forwards /api/tenant/**).
 */
@RestController
@RequestMapping("/internal")
@RequiredArgsConstructor
@Slf4j
public class InternalController {

    private final UserManagementService userManagementService;

    /** Called by platform-service after it provisions a tenant admin's login. */
    @PostMapping("/tenant-users")
    @ResponseStatus(HttpStatus.CREATED)
    public void provisionTenantUser(@RequestBody ProvisionTenantUserRequest request) {
        log.info("Internal provisioning of tenant profile for {} in tenant {}", request.email(), request.tenantId());
        userManagementService.provisionExistingUser(request);
    }
}
