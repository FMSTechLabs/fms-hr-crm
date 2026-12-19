package com.fms.hr_crm.tenant.voice.controller;

import com.fms.hr_crm.tenant.security.TenantUser;
import com.fms.hr_crm.tenant.voice.model.dto.request.CostEstimateRequest;
import com.fms.hr_crm.tenant.voice.model.dto.request.VoiceCostConfigurationRequest;
import com.fms.hr_crm.tenant.voice.model.dto.response.VoiceCostConfigurationResponse;
import com.fms.hr_crm.tenant.voice.service.VoiceCostConfigurationService;
import com.fms.hr_crm.tenant.voice.service.cost.CostBreakdown;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/** AI Calling Centre → Pricing. Tenant admins only. */
@RestController
@RequestMapping("/api/tenant/voice/costs")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('AI_SETTINGS_MANAGE')")
public class VoiceCostController {

    private final VoiceCostConfigurationService service;

    @GetMapping
    public List<VoiceCostConfigurationResponse> list(@AuthenticationPrincipal TenantUser user,
                                                     @RequestParam(required = false) UUID providerConfigId) {
        return service.list(user.getTenantId(), providerConfigId);
    }

    @GetMapping("/{id}")
    public VoiceCostConfigurationResponse get(@AuthenticationPrincipal TenantUser user, @PathVariable UUID id) {
        return service.get(user.getTenantId(), id);
    }

    @PostMapping
    public ResponseEntity<VoiceCostConfigurationResponse> create(@AuthenticationPrincipal TenantUser user,
                                                                 @Valid @RequestBody VoiceCostConfigurationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(user.getTenantId(), request));
    }

    @PutMapping("/{id}")
    public VoiceCostConfigurationResponse update(@AuthenticationPrincipal TenantUser user, @PathVariable UUID id,
                                                 @Valid @RequestBody VoiceCostConfigurationRequest request) {
        return service.update(user.getTenantId(), id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal TenantUser user, @PathVariable UUID id) {
        service.delete(user.getTenantId(), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/estimate")
    public CostBreakdown estimate(@AuthenticationPrincipal TenantUser user, @Valid @RequestBody CostEstimateRequest request) {
        return service.estimate(user.getTenantId(), request.costConfigurationId(), request.durationSeconds());
    }
}
