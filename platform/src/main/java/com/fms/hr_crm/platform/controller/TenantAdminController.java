package com.fms.hr_crm.platform.controller;

import com.fms.hr_crm.platform.model.dto.TenantAdminRequest;
import com.fms.hr_crm.platform.security.ContextUser;
import com.fms.hr_crm.platform.service.TenantAdminService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/platform/tenants")
@RequiredArgsConstructor
public class TenantAdminController {

    private final TenantAdminService tenantAdminService;

    /** Provisions an additional TENANT_ADMIN for an existing tenant. */
    @PostMapping("/{id}/admin")
    public ResponseEntity<Void> provisionAdmin(
            @PathVariable UUID id,
            @Valid @RequestBody TenantAdminRequest request,
            @AuthenticationPrincipal ContextUser currentUser) {
        tenantAdminService.provisionAdmin(id, request, currentUser.getEmail());
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }
}
