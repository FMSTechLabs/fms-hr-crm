package com.fms.hr_crm.platform.controller;

import com.fms.hr_crm.platform.model.dto.TenantResponse;
import com.fms.hr_crm.platform.model.dto.UpdateLicenseRequest;
import com.fms.hr_crm.platform.security.ContextUser;
import com.fms.hr_crm.platform.service.LicenseService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/platform/tenants")
@RequiredArgsConstructor
public class LicenseController {

    private final LicenseService licenseService;

    @PutMapping("/{id}/license")
    public ResponseEntity<TenantResponse> updateLicense(
            @PathVariable UUID id,
            @RequestBody UpdateLicenseRequest request,
            @AuthenticationPrincipal ContextUser currentUser) {
        return ResponseEntity.ok(licenseService.updateLicense(id, request, currentUser.getEmail()));
    }
}
