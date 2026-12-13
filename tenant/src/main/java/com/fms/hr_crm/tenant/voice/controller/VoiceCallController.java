package com.fms.hr_crm.tenant.voice.controller;

import com.fms.hr_crm.tenant.security.TenantUser;
import com.fms.hr_crm.tenant.voice.model.dto.request.StartVoiceCallRequest;
import com.fms.hr_crm.tenant.voice.model.dto.response.PageResponse;
import com.fms.hr_crm.tenant.voice.model.dto.response.VoiceCallDetailResponse;
import com.fms.hr_crm.tenant.voice.model.dto.response.VoiceCallResponse;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceCallStatus;
import com.fms.hr_crm.tenant.voice.provider.ProviderType;
import com.fms.hr_crm.tenant.voice.service.calls.VoiceCallService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.UUID;

/**
 * AI calls to single leads and call history. Admins see all calls of their tenant; agents only calls for
 * leads assigned to them. Starting a call only queues it (202 Accepted); dialling happens in the background.
 */
@RestController
@RequestMapping("/api/tenant/voice/calls")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('TENANT_ADMIN', 'TENANT_AGENT')")
public class VoiceCallController {

    private final VoiceCallService service;

    @PostMapping
    public ResponseEntity<VoiceCallResponse> start(@AuthenticationPrincipal TenantUser user,
                                                   @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
                                                   @Valid @RequestBody StartVoiceCallRequest request) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(service.startCall(user, request, idempotencyKey));
    }

    @GetMapping
    public PageResponse<VoiceCallResponse> list(@AuthenticationPrincipal TenantUser user,
                                        @RequestParam(required = false) UUID leadId,
                                        @RequestParam(required = false) VoiceCallStatus status,
                                        @RequestParam(required = false) ProviderType providerType,
                                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                        @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.listCalls(user, leadId, status, providerType, from, to, page, size));
    }

    @GetMapping("/{callId}")
    public VoiceCallDetailResponse get(@AuthenticationPrincipal TenantUser user, @PathVariable UUID callId) {
        return service.getCall(user, callId);
    }

    @PostMapping("/{callId}/terminate")
    public VoiceCallResponse terminate(@AuthenticationPrincipal TenantUser user, @PathVariable UUID callId) {
        return service.terminateCall(user, callId);
    }
}
