package com.fms.hr_crm.tenant.voice.service.calls;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fms.hr_crm.tenant.model.entity.Lead;
import com.fms.hr_crm.tenant.repository.LeadRepository;
import com.fms.hr_crm.tenant.security.RecordAccess;
import com.fms.hr_crm.tenant.security.TenantUser;
import com.fms.hr_crm.tenant.voice.config.VoiceCallingProperties;
import com.fms.hr_crm.tenant.voice.exception.VoiceCallConflictException;
import com.fms.hr_crm.tenant.voice.exception.VoiceResourceNotFoundException;
import com.fms.hr_crm.tenant.voice.jobs.VoiceJobQueue;
import com.fms.hr_crm.tenant.voice.model.dto.request.StartVoiceCallRequest;
import com.fms.hr_crm.tenant.voice.model.dto.response.VoiceCallDetailResponse;
import com.fms.hr_crm.tenant.voice.model.dto.response.VoiceCallEventResponse;
import com.fms.hr_crm.tenant.voice.model.dto.response.VoiceCallResponse;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceCall;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceProviderConfig;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceCallEventSource;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceCallStatus;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceJobType;
import com.fms.hr_crm.tenant.voice.provider.ProviderErrorKind;
import com.fms.hr_crm.tenant.voice.provider.ProviderException;
import com.fms.hr_crm.tenant.voice.provider.ProviderType;
import com.fms.hr_crm.tenant.voice.provider.VoiceProviderRegistry;
import com.fms.hr_crm.tenant.voice.provider.model.TranscriptSegment;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallEventRepository;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallRepository;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallTranscriptRepository;
import com.fms.hr_crm.tenant.voice.repository.VoiceProviderConfigRepository;
import com.fms.hr_crm.tenant.voice.service.VoiceProviderConfigService;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Single-lead AI calls: start, list, view and stop. Starting only records the call and queues it; the
 * provider is contacted by the background worker, never inside the HTTP request.
 * Admins can call and see every lead of their tenant; agents only leads assigned to them.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class VoiceCallService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final TypeReference<List<TranscriptSegment>> TRANSCRIPT_TYPE = new TypeReference<>() {};

    private final VoiceCallRepository callRepository;
    private final VoiceCallEventRepository eventRepository;
    private final VoiceCallTranscriptRepository transcriptRepository;
    private final VoiceProviderConfigRepository configRepository;
    private final VoiceProviderConfigService configService;
    private final VoiceProviderRegistry registry;
    private final VoiceCallStateService stateService;
    private final VoiceJobQueue jobQueue;
    private final LeadRepository leadRepository;
    private final PhoneNumberNormalizer phoneNormalizer;
    private final VoiceCallingProperties properties;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final RecordAccess recordAccess;
    private final com.fms.hr_crm.tenant.billing.PlanGuard planGuard;
    private final com.fms.hr_crm.tenant.voice.compliance.ComplianceService compliance;

    /** Queues an AI call to a lead. The same Idempotency-Key always returns the same call. */
    @Transactional
    public VoiceCallResponse startCall(TenantUser user, StartVoiceCallRequest request, String idempotencyKey) {
        var tenantId = user.getTenantId();
        var key = normalizeKey(idempotencyKey);
        if (key != null) {
            var existing = callRepository.findByTenantIdAndIdempotencyKey(tenantId, key);
            if (existing.isPresent()) {
                log.info("Idempotent replay for call {}", existing.get().getId());
                return toResponse(existing.get());
            }
        }
        var lead = leadRepository.findByIdAndTenantId(request.leadId(), tenantId)
                .orElseThrow(() -> new VoiceResourceNotFoundException("Lead", request.leadId()));
        assertCanCall(user, lead);
        if (lead.isDoNotCall()) {
            throw new VoiceCallConflictException("This lead is marked do not call");
        }
        planGuard.assertCanStartAiCall(tenantId);

        var config = chooseConfig(tenantId, request.providerConfigId());
        var readiness = configService.checkReadiness(tenantId, config.getId());
        if (!readiness.ready()) {
            throw new VoiceCallConflictException("Provider '" + config.getName() + "' is not ready: "
                    + String.join("; ", readiness.issues()));
        }
        registry.getForCalling(config.getProviderType()); // re-checks sandbox / live-call rules

        var phone = phoneNormalizer.toE164(lead.getPhone())
                .orElseThrow(() -> new IllegalArgumentException("This lead has no valid phone number to call"));
        compliance.blockReason(tenantId, phone, clock.instant()).ifPresent(reason -> {
            throw new VoiceCallConflictException(reason);
        });
        if (callRepository.existsByTenantIdAndLeadIdAndStatusIn(tenantId, lead.getId(), VoiceCallStatus.ACTIVE)) {
            throw new VoiceCallConflictException("An AI call to this lead is already in progress");
        }
        var cooldownStart = clock.instant().minusSeconds(properties.leadCooldownSeconds());
        if (properties.leadCooldownSeconds() > 0
                && callRepository.existsByTenantIdAndLeadIdAndQueuedAtAfter(tenantId, lead.getId(), cooldownStart)) {
            throw new VoiceCallConflictException("This lead was called moments ago; please wait "
                    + properties.leadCooldownSeconds() + " seconds between calls");
        }

        VoiceCall call;
        try {
            call = callRepository.saveAndFlush(VoiceCall.builder()
                    .tenantId(tenantId)
                    .leadId(lead.getId())
                    .providerConfigId(config.getId())
                    .providerType(config.getProviderType())
                    .phoneE164(phone)
                    .status(VoiceCallStatus.QUEUED)
                    .initiatedByUserId(user.getUserId())
                    .leadAgentId(lead.getAssignedAgentId())
                    .idempotencyKey(key)
                    .queuedAt(clock.instant())
                    .build());
        } catch (DataIntegrityViolationException e) {
            throw new VoiceCallConflictException("This call request was already submitted");
        }
        stateService.recordEvent(call, VoiceCallStateService.EVENT_STATUS, VoiceCallStatus.QUEUED,
                VoiceCallEventSource.CRM, "Requested from the CRM");
        jobQueue.enqueue(tenantId, VoiceJobType.DIAL_CALL, call.getId(), null, Duration.ZERO);
        log.info("AI call {} queued for lead {} via {} by user {}", call.getId(), lead.getId(),
                config.getProviderType(), user.getUserId());
        return toResponse(call, lead, config);
    }

    /**
     * Queues one call of a campaign. The campaign runner has already checked the plan, compliance and the lead;
     * this checks the provider and that no call to the lead is active. The key makes a retried tick harmless.
     */
    @Transactional
    public VoiceCall queueCampaignCall(UUID tenantId, UUID campaignId, Lead lead, String phoneE164, UUID providerConfigId,
                                       UUID initiatedBy, String idempotencyKey) {
        var existing = callRepository.findByTenantIdAndIdempotencyKey(tenantId, idempotencyKey);
        if (existing.isPresent()) {
            return existing.get();
        }
        var config = chooseConfig(tenantId, providerConfigId);
        var readiness = configService.checkReadiness(tenantId, config.getId());
        if (!readiness.ready()) {
            throw new VoiceCallConflictException("Provider '" + config.getName() + "' is not ready: "
                    + String.join("; ", readiness.issues()));
        }
        registry.getForCalling(config.getProviderType());
        if (callRepository.existsByTenantIdAndLeadIdAndStatusIn(tenantId, lead.getId(), VoiceCallStatus.ACTIVE)) {
            throw new VoiceCallConflictException("An AI call to this lead is already in progress");
        }
        var call = callRepository.saveAndFlush(VoiceCall.builder()
                .tenantId(tenantId)
                .leadId(lead.getId())
                .campaignId(campaignId)
                .providerConfigId(config.getId())
                .providerType(config.getProviderType())
                .phoneE164(phoneE164)
                .status(VoiceCallStatus.QUEUED)
                .initiatedByUserId(initiatedBy)
                .leadAgentId(lead.getAssignedAgentId())
                .idempotencyKey(idempotencyKey)
                .queuedAt(clock.instant())
                .build());
        stateService.recordEvent(call, VoiceCallStateService.EVENT_STATUS, VoiceCallStatus.QUEUED,
                VoiceCallEventSource.CRM, "Started by a campaign");
        jobQueue.enqueue(tenantId, VoiceJobType.DIAL_CALL, call.getId(), null, Duration.ZERO);
        log.info("Campaign {} queued call {} to lead {}", campaignId, call.getId(), lead.getId());
        return call;
    }

    /** Calls visible to the user, newest first, with optional filters. */
    @Transactional(readOnly = true)
    public Page<VoiceCallResponse> listCalls(TenantUser user, UUID leadId, VoiceCallStatus status, ProviderType providerType,
                                             LocalDate from, LocalDate to, int page, int size) {
        var tenantId = user.getTenantId();
        Specification<VoiceCall> spec = (root, query, cb) -> {
            var predicates = new ArrayList<Predicate>();
            predicates.add(cb.equal(root.get("tenantId"), tenantId));
            recordAccess.visibleAssignees(user).ifPresent(ids -> predicates.add(cb.or(
                    root.get("leadAgentId").in(ids), cb.equal(root.get("initiatedByUserId"), user.getUserId()))));
            if (leadId != null) predicates.add(cb.equal(root.get("leadId"), leadId));
            if (status != null) predicates.add(cb.equal(root.get("status"), status));
            if (providerType != null) predicates.add(cb.equal(root.get("providerType"), providerType));
            if (from != null) predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from.atStartOfDay()));
            if (to != null) predicates.add(cb.lessThan(root.get("createdAt"), to.plusDays(1).atStartOfDay()));
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        var pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        var result = callRepository.findAll(spec, pageable);
        var leadNames = leadNames(result.getContent().stream().map(VoiceCall::getLeadId).collect(Collectors.toSet()));
        var providerNames = providerNames(tenantId);
        return result.map(c -> VoiceCallResponse.from(c, leadNames.get(c.getLeadId()), providerNames.get(c.getProviderConfigId())));
    }

    /** One call with its timeline and transcript. */
    @Transactional(readOnly = true)
    public VoiceCallDetailResponse getCall(TenantUser user, UUID callId) {
        var call = findAccessible(user, callId);
        var events = eventRepository.findAllByCallIdOrderByOccurredAtAscCreatedAtAsc(call.getId()).stream()
                .map(VoiceCallEventResponse::from).toList();
        boolean mayHear = user.can(com.fms.hr_crm.common.security.Permission.AI_TRANSCRIPTS_VIEW);
        var transcript = !mayHear ? List.<TranscriptSegment>of()
                : transcriptRepository.findByCallId(call.getId()).map(t -> readTranscript(t.getSegmentsJson())).orElse(List.of());
        return new VoiceCallDetailResponse(toResponse(call), call.getBillableSec(), mayHear ? call.getRecordingUrl() : null,
                call.getSummary(), call.getErrorDetail(), call.getLanguage(), events, transcript,
                readAnalysis(call.getAnalysisJson()), mayHear);
    }

    private java.util.Map<String, String> readAnalysis(String json) {
        if (json == null || json.isBlank()) {
            return java.util.Map.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<java.util.LinkedHashMap<String, String>>() {});
        } catch (Exception e) {
            log.warn("Unreadable call analysis: {}", e.getMessage());
            return java.util.Map.of();
        }
    }

    /** Stops a call. A call the provider has not received yet is simply cancelled. */
    public VoiceCallResponse terminateCall(TenantUser user, UUID callId) {
        var call = findAccessible(user, callId);
        if (call.getStatus().isTerminal()) {
            throw new VoiceCallConflictException("This call has already finished");
        }
        if (call.getProviderCallId() != null) {
            var adapter = registry.find(call.getProviderType()).orElseThrow(() -> new ProviderException(call.getProviderType(),
                    ProviderErrorKind.NOT_SUPPORTED, "No adapter for " + call.getProviderType()));
            try {
                adapter.terminateCall(configService.resolveContext(call.getTenantId(), call.getProviderConfigId()), call.getProviderCallId());
            } catch (ProviderException e) {
                if (e.getKind() == ProviderErrorKind.BAD_REQUEST) {
                    throw new VoiceCallConflictException("The provider could not stop this call (it may already be connected)");
                }
                throw e;
            }
        }
        stateService.finish(call.getId(), VoiceCallStatus.CANCELLED, "CANCELLED_BY_USER", "Stopped by a CRM user");
        log.info("Call {} stopped by user {}", callId, user.getUserId());
        return toResponse(callRepository.findById(callId).orElseThrow());
    }

    private void assertCanCall(TenantUser user, Lead lead) {
        if (!recordAccess.canSee(user, lead.getAssignedAgentId())) {
            throw new AccessDeniedException("You can only call leads you are allowed to see");
        }
    }

    private VoiceCall findAccessible(TenantUser user, UUID callId) {
        var call = callRepository.findByIdAndTenantId(callId, user.getTenantId())
                .orElseThrow(() -> new VoiceResourceNotFoundException("Voice call", callId));
        if (!recordAccess.canSee(user, call.getLeadAgentId()) && !user.getUserId().equals(call.getInitiatedByUserId())) {
            throw new VoiceResourceNotFoundException("Voice call", callId); // don't reveal other agents' calls
        }
        return call;
    }

    private VoiceProviderConfig chooseConfig(UUID tenantId, UUID requested) {
        if (requested != null) {
            return configRepository.findByIdAndTenantId(requested, tenantId)
                    .orElseThrow(() -> new VoiceResourceNotFoundException("Voice provider configuration", requested));
        }
        var defaults = configRepository.findAllByTenantIdAndDefaultConfigTrue(tenantId);
        if (!defaults.isEmpty()) {
            return defaults.get(0);
        }
        var enabled = configRepository.findAllByTenantIdOrderByCreatedAtAsc(tenantId).stream().filter(VoiceProviderConfig::isEnabled).toList();
        if (enabled.size() == 1) {
            return enabled.get(0);
        }
        throw new VoiceCallConflictException(enabled.isEmpty()
                ? "No AI calling provider is set up yet. Ask an admin to add one under AI Calling Centre."
                : "Several providers are enabled; ask an admin to mark one as default");
    }

    private VoiceCallResponse toResponse(VoiceCall call) {
        var lead = leadRepository.findByIdAndTenantId(call.getLeadId(), call.getTenantId()).orElse(null);
        var config = configRepository.findByIdAndTenantId(call.getProviderConfigId(), call.getTenantId()).orElse(null);
        return toResponse(call, lead, config);
    }

    private static VoiceCallResponse toResponse(VoiceCall call, Lead lead, VoiceProviderConfig config) {
        return VoiceCallResponse.from(call, lead == null ? null : fullName(lead), config == null ? null : config.getName());
    }

    private Map<UUID, String> leadNames(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        var names = new HashMap<UUID, String>();
        leadRepository.findAllById(ids).forEach(l -> names.put(l.getId(), fullName(l)));
        return names;
    }

    private Map<UUID, String> providerNames(UUID tenantId) {
        return configRepository.findAllByTenantIdOrderByCreatedAtAsc(tenantId).stream()
                .collect(Collectors.toMap(VoiceProviderConfig::getId, VoiceProviderConfig::getName, (a, b) -> a));
    }

    private static String fullName(Lead lead) {
        return lead.getLastName() == null || lead.getLastName().isBlank()
                ? lead.getFirstName() : lead.getFirstName() + " " + lead.getLastName();
    }

    private List<TranscriptSegment> readTranscript(String json) {
        try {
            return objectMapper.readValue(json, TRANSCRIPT_TYPE);
        } catch (JsonProcessingException e) {
            log.warn("Stored transcript could not be read");
            return List.of();
        }
    }

    private static String normalizeKey(String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        var trimmed = key.strip();
        if (trimmed.length() > 100) {
            throw new IllegalArgumentException("Idempotency-Key must be at most 100 characters");
        }
        return trimmed;
    }

}
