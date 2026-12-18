package com.fms.hr_crm.platform.controller;

import com.fms.hr_crm.platform.model.dto.ProvisioningStatusResponse;
import com.fms.hr_crm.platform.model.dto.RetryProvisioningRequest;
import com.fms.hr_crm.platform.security.ContextUser;
import com.fms.hr_crm.platform.service.TenantProvisioningService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/**
 * A tenant's provisioning state (any platform user) and retry of a failed provisioning (PLATFORM_ADMIN, see the
 * module's security chain).
 */
@RestController
@RequestMapping("/api/platform/tenants/{id}/provisioning")
@RequiredArgsConstructor
public class TenantProvisioningController {

    private final TenantProvisioningService provisioningService;

    @GetMapping
    public ResponseEntity<ProvisioningStatusResponse> status(@PathVariable UUID id) {
        return ResponseEntity.ok(provisioningService.status(id));
    }

    @PostMapping("/retry")
    public ResponseEntity<ProvisioningStatusResponse> retry(
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) RetryProvisioningRequest request,
            @AuthenticationPrincipal ContextUser currentUser) {
        return ResponseEntity.ok(provisioningService.retry(id, request, currentUser.getEmail()));
    }
}
