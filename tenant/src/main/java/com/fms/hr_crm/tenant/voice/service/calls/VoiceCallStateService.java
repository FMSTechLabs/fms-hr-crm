package com.fms.hr_crm.tenant.voice.service.calls;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceCall;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceCallEvent;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceCallTranscript;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceCallEventSource;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceCallStatus;
import com.fms.hr_crm.tenant.voice.provider.model.ProviderCallSnapshot;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallEventRepository;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallRepository;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallTranscriptRepository;
import com.fms.hr_crm.tenant.voice.service.VoiceCostConfigurationService;
import com.fms.hr_crm.tenant.voice.service.cost.CostRates;
import com.fms.hr_crm.tenant.voice.service.cost.VoiceCostCalculator;
import com.fms.hr_crm.tenant.voice.exception.VoiceResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * The single place where a call's stored state changes. Applying the same snapshot twice changes nothing,
 * and status only moves forward, so duplicate, late or out-of-order provider events are harmless.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class VoiceCallStateService {

    public static final String EVENT_STATUS = "STATUS_CHANGED";
    public static final String EVENT_TRANSCRIPT = "TRANSCRIPT_READY";
    public static final String EVENT_RECORDING = "RECORDING_READY";

    private final VoiceCallRepository callRepository;
    private final VoiceCallEventRepository eventRepository;
    private final VoiceCallTranscriptRepository transcriptRepository;
    private final VoiceCostConfigurationService costConfigurationService;
    private final VoiceCostCalculator costCalculator;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final com.fms.hr_crm.tenant.voice.outcome.CallOutcomeService outcomes;

    /** Merges what the provider reports into the call. Returns true when anything changed. */
    @Transactional
    public boolean applySnapshot(UUID callId, ProviderCallSnapshot snapshot, VoiceCallEventSource source) {
        var call = find(callId);
        var now = clock.instant();
        boolean changed = false;

        var next = VoiceCallStatus.from(snapshot.status());
        if (next != null && next.rank() > call.getStatus().rank()) {
            call.setStatus(next);
            changed = true;
            addEvent(call, EVENT_STATUS, next, source, now, next.isTerminal() ? snapshot.errorCode() : null);
            if (next == VoiceCallStatus.IN_PROGRESS && call.getAnsweredAt() == null) {
                call.setAnsweredAt(snapshot.answeredAt() != null ? snapshot.answeredAt() : now);
            }
            if (next.isTerminal() && call.getEndedAt() == null) {
                call.setEndedAt(snapshot.endedAt() != null ? snapshot.endedAt() : now);
            }
            if (next.isTerminal() && next != VoiceCallStatus.COMPLETED && call.getErrorCode() == null) {
                call.setErrorCode(truncate(snapshot.errorCode(), 100));
                call.setErrorDetail(truncate(snapshot.errorMessage(), 1000));
            }
            log.info("Call {} is now {} (via {})", call.getId(), next, source);
        }
        if (call.getAnsweredAt() == null && snapshot.answeredAt() != null) {
            call.setAnsweredAt(snapshot.answeredAt());
            changed = true;
        }

        var usage = snapshot.usage();
        if (usage.durationSeconds() != null && usage.durationSeconds() > 0 && !usage.durationSeconds().equals(call.getDurationSec())) {
            call.setDurationSec(usage.durationSeconds());
            changed = true;
        }
        if (usage.billableSeconds() != null && usage.billableSeconds() > 0 && !usage.billableSeconds().equals(call.getBillableSec())) {
            call.setBillableSec(usage.billableSeconds());
            changed = true;
        }
        if (usage.providerCost() != null && usage.currency() != null) {
            call.setProviderCost(usage.providerCost());
            call.setCostCurrency(usage.currency());
            changed = true;
        }
        if (snapshot.recordingUrl() != null && !snapshot.recordingUrl().equals(call.getRecordingUrl())) {
            call.setRecordingUrl(truncate(snapshot.recordingUrl(), 1000));
            addEvent(call, EVENT_RECORDING, null, source, now, null);
            changed = true;
        }
        if (snapshot.summary() != null && !snapshot.summary().isBlank() && !snapshot.summary().equals(call.getSummary())) {
            call.setSummary(snapshot.summary());
            changed = true;
        }
        if (!snapshot.analysis().isEmpty()) {
            var json = toJson(snapshot.analysis());
            if (json != null && !json.equals(call.getAnalysisJson())) {
                call.setAnalysisJson(json);
                changed = true;
            }
        }
        var classification = snapshot.analysis().get("classification");
        if (classification != null && !classification.equals(call.getOutcome())) {
            call.setOutcome(truncate(classification, 50));
            changed = true;
        }
        if (!snapshot.transcript().isEmpty() && transcriptRepository.findByCallId(call.getId()).isEmpty()) {
            saveTranscript(call, snapshot);
            addEvent(call, EVENT_TRANSCRIPT, null, source, now, snapshot.transcript().size() + " lines");
            changed = true;
        }
        if (call.getStatus().isTerminal() && refreshEstimate(call)) {
            changed = true;
        }
        if (changed) {
            callRepository.save(call);
            outcomes.process(call);
        }
        return changed;
    }

    /** Marks the provider as having accepted the call. */
    @Transactional
    public void markDialed(UUID callId, String providerCallId) {
        var call = find(callId);
        call.setProviderCallId(providerCallId);
        if (call.getStatus() == VoiceCallStatus.QUEUED) {
            call.setStatus(VoiceCallStatus.DIALING);
        }
        call.setDialedAt(clock.instant());
        addEvent(call, EVENT_STATUS, VoiceCallStatus.DIALING, VoiceCallEventSource.CRM, clock.instant(), "Accepted by provider");
        callRepository.save(call);
    }

    /** Ends a call that is not finished yet (failure before or during dialing, cancellation, status unknown). */
    @Transactional
    public boolean finish(UUID callId, VoiceCallStatus status, String errorCode, String detail) {
        if (!status.isTerminal()) {
            throw new IllegalArgumentException("Not a final status: " + status);
        }
        var call = find(callId);
        if (call.getStatus().isTerminal()) {
            return false;
        }
        call.setStatus(status);
        call.setEndedAt(clock.instant());
        call.setErrorCode(truncate(errorCode, 100));
        call.setErrorDetail(truncate(detail, 1000));
        addEvent(call, EVENT_STATUS, status, VoiceCallEventSource.CRM, clock.instant(), truncate(detail, 500));
        callRepository.save(call);
        outcomes.process(call);
        log.info("Call {} finished by CRM as {} ({})", callId, status, errorCode);
        return true;
    }

    /** Adds a timeline entry for a call. */
    @Transactional
    public void recordEvent(VoiceCall call, String type, VoiceCallStatus status, VoiceCallEventSource source, String detail) {
        addEvent(call, type, status, source, clock.instant(), detail);
    }

    private boolean refreshEstimate(VoiceCall call) {
        int seconds = call.getDurationSec() == null ? 0 : call.getDurationSec();
        var date = (call.getEndedAt() != null ? call.getEndedAt() : clock.instant()).atZone(ZoneOffset.UTC).toLocalDate();
        var config = costConfigurationService.findEffective(call.getTenantId(), call.getProviderConfigId(), date);
        if (config.isEmpty()) {
            return false;
        }
        var estimate = costCalculator.estimate(CostRates.from(config.get()), seconds);
        if (estimate.total().compareTo(call.getEstimatedCost() == null ? java.math.BigDecimal.valueOf(-1) : call.getEstimatedCost()) == 0) {
            return false;
        }
        call.setEstimatedCost(estimate.total());
        if (call.getProviderCost() == null) {
            call.setCostCurrency(estimate.currency());
        }
        return true;
    }

    private void saveTranscript(VoiceCall call, ProviderCallSnapshot snapshot) {
        try {
            transcriptRepository.save(VoiceCallTranscript.builder()
                    .tenantId(call.getTenantId())
                    .callId(call.getId())
                    .segmentsJson(objectMapper.writeValueAsString(snapshot.transcript()))
                    .build());
        } catch (JsonProcessingException e) {
            log.warn("Transcript for call {} could not be stored", call.getId());
        }
    }

    private void addEvent(VoiceCall call, String type, VoiceCallStatus status, VoiceCallEventSource source, Instant at, String detail) {
        eventRepository.save(VoiceCallEvent.builder()
                .tenantId(call.getTenantId())
                .callId(call.getId())
                .eventType(type)
                .status(status)
                .source(source)
                .occurredAt(at)
                .detail(truncate(detail, 500))
                .build());
    }

    private String toJson(java.util.Map<String, String> analysis) {
        try {
            return objectMapper.writeValueAsString(new java.util.TreeMap<>(analysis));
        } catch (JsonProcessingException e) {
            log.warn("Could not store call analysis: {}", e.getMessage());
            return null;
        }
    }

    private VoiceCall find(UUID callId) {
        return callRepository.findById(callId).orElseThrow(() -> new VoiceResourceNotFoundException("Voice call", callId));
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
