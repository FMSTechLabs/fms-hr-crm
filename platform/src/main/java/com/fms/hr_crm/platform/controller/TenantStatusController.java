package com.fms.hr_crm.platform.controller;

import com.fms.hr_crm.platform.model.dto.TenantResponse;
import com.fms.hr_crm.platform.security.ContextUser;
import com.fms.hr_crm.platform.service.TenantStatusService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/platform/tenants")
@RequiredArgsConstructor
public class TenantStatusController {

    private final TenantStatusService tenantStatusService;

    @PutMapping("/{id}/activate")
    public ResponseEntity<TenantResponse> activate(
            @PathVariable UUID id,
            @AuthenticationPrincipal ContextUser currentUser) {
        return ResponseEntity.ok(tenantStatusService.activate(id, currentUser.getEmail()));
    }

    @PutMapping("/{id}/suspend")
    public ResponseEntity<TenantResponse> suspend(
            @PathVariable UUID id,
            @AuthenticationPrincipal ContextUser currentUser) {
        return ResponseEntity.ok(tenantStatusService.suspend(id, currentUser.getEmail()));
    }

    @PutMapping("/{id}/deactivate")
    public ResponseEntity<TenantResponse> deactivate(
            @PathVariable UUID id,
            @AuthenticationPrincipal ContextUser currentUser) {
        return ResponseEntity.ok(tenantStatusService.deactivate(id, currentUser.getEmail()));
    }
}
