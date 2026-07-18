package com.fms.hr_crm.platform.controller;

import com.fms.hr_crm.platform.model.dto.CreateTenantRequest;
import com.fms.hr_crm.platform.model.dto.TenantResponse;
import com.fms.hr_crm.platform.model.dto.UpdateTenantRequest;
import com.fms.hr_crm.platform.security.ContextUser;
import com.fms.hr_crm.platform.service.TenantService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/**
 * Tenant CRUD — create, read, update, delete.
 * Status transitions → {@link TenantStatusController}
 * Admin provisioning → {@link TenantAdminController}
 * Subscriptions      → {@link SubscriptionController}
 * License limits     → {@link LicenseController}
 * Dashboard          → {@link DashboardController}
 */
@RestController
@RequestMapping("/api/platform")
@RequiredArgsConstructor
@Slf4j
public class PlatformController {

    private final TenantService tenantService;

    @GetMapping("/tenants")
    public ResponseEntity<Page<TenantResponse>> listTenants(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0")  int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(tenantService.listTenants(status, search, page, size));
    }

    @GetMapping("/tenants/{id}")
    public ResponseEntity<TenantResponse> getTenant(@PathVariable UUID id) {
        return ResponseEntity.ok(tenantService.getTenant(id));
    }

    @PostMapping("/tenants")
    public ResponseEntity<TenantResponse> createTenant(
            @Valid @RequestBody CreateTenantRequest request,
            @AuthenticationPrincipal ContextUser currentUser) {
        log.info("Creating tenant '{}' — actor={}", request.name(), currentUser.getEmail());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(tenantService.createTenant(request, currentUser.getEmail()));
    }

    @PutMapping("/tenants/{id}")
    public ResponseEntity<TenantResponse> updateTenant(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateTenantRequest request,
            @AuthenticationPrincipal ContextUser currentUser) {
        return ResponseEntity.ok(tenantService.updateTenant(id, request, currentUser.getEmail()));
    }

    @DeleteMapping("/tenants/{id}")
    public ResponseEntity<Void> deleteTenant(
            @PathVariable UUID id,
            @AuthenticationPrincipal ContextUser currentUser) {
        tenantService.deleteTenant(id, currentUser.getEmail());
        return ResponseEntity.noContent().build();
    }
}
