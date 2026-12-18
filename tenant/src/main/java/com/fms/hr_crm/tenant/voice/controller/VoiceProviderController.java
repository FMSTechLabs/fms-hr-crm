package com.fms.hr_crm.tenant.voice.controller;

import com.fms.hr_crm.tenant.security.TenantUser;
import com.fms.hr_crm.tenant.voice.model.dto.request.CreateVoiceProviderConfigRequest;
import com.fms.hr_crm.tenant.voice.model.dto.request.UpdateVoiceProviderConfigRequest;
import com.fms.hr_crm.tenant.voice.model.dto.response.ProviderReadinessResponse;
import com.fms.hr_crm.tenant.voice.model.dto.response.ProviderTypeResponse;
import com.fms.hr_crm.tenant.voice.model.dto.response.VoiceProviderConfigResponse;
import com.fms.hr_crm.tenant.voice.service.VoiceProviderConfigService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/** AI Calling Centre → Provider Configuration. Tenant admins only; tenantId always comes from the JWT. */
@RestController
@RequestMapping("/api/tenant/voice/providers")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('AI_SETTINGS_MANAGE')")
public class VoiceProviderController {

    private final VoiceProviderConfigService service;

    @GetMapping("/types")
    public List<ProviderTypeResponse> listProviderTypes() {
        return service.listProviderTypes();
    }

    @GetMapping
    public List<VoiceProviderConfigResponse> list(@AuthenticationPrincipal TenantUser user) {
        return service.listConfigs(user.getTenantId());
    }

    @GetMapping("/{configId}")
    public VoiceProviderConfigResponse get(@AuthenticationPrincipal TenantUser user, @PathVariable UUID configId) {
        return service.getConfig(user.getTenantId(), configId);
    }

    @PostMapping
    public ResponseEntity<VoiceProviderConfigResponse> create(@AuthenticationPrincipal TenantUser user,
                                                              @Valid @RequestBody CreateVoiceProviderConfigRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createConfig(user.getTenantId(), request));
    }

    @PutMapping("/{configId}")
    public VoiceProviderConfigResponse update(@AuthenticationPrincipal TenantUser user, @PathVariable UUID configId,
                                              @Valid @RequestBody UpdateVoiceProviderConfigRequest request) {
        return service.updateConfig(user.getTenantId(), configId, request);
    }

    @DeleteMapping("/{configId}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal TenantUser user, @PathVariable UUID configId) {
        service.deleteConfig(user.getTenantId(), configId);
        return ResponseEntity.noContent().build();
    }

    /** Checks configuration readiness. Does not contact the provider and never places a call. */
    @PostMapping("/{configId}/test")
    public ProviderReadinessResponse test(@AuthenticationPrincipal TenantUser user, @PathVariable UUID configId) {
        return service.checkReadiness(user.getTenantId(), configId);
    }
}
