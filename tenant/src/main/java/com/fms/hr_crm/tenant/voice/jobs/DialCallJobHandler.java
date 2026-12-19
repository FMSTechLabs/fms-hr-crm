package com.fms.hr_crm.tenant.voice.jobs;

import com.fms.hr_crm.tenant.voice.config.VoiceCallingProperties;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceJob;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceCallStatus;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceJobType;
import com.fms.hr_crm.tenant.voice.provider.ProviderErrorKind;
import com.fms.hr_crm.tenant.voice.provider.ProviderException;
import com.fms.hr_crm.tenant.voice.provider.VoiceProviderRegistry;
import com.fms.hr_crm.tenant.voice.provider.model.OutboundCallRequest;
import com.fms.hr_crm.tenant.voice.provider.model.VoiceLanguage;
import com.fms.hr_crm.tenant.repository.LeadRepository;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallRepository;
import com.fms.hr_crm.tenant.voice.repository.VoiceProviderConfigRepository;
import com.fms.hr_crm.tenant.voice.service.VoiceProviderConfigService;
import com.fms.hr_crm.tenant.voice.service.calls.VoiceCallStateService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.LinkedHashMap;

/**
 * Places a queued call with its provider. Safe to run twice: only a call still in QUEUED is dialled.
 * Respects the configuration's concurrent-call limit, and never retries a request whose outcome is unknown.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DialCallJobHandler implements VoiceJobHandler {

    static final Duration CONCURRENCY_WAIT = Duration.ofSeconds(15);

    private final VoiceCallRepository callRepository;
    private final VoiceProviderConfigRepository configRepository;
    private final VoiceProviderConfigService configService;
    private final VoiceProviderRegistry registry;
    private final VoiceCallStateService stateService;
    private final VoiceJobQueue jobQueue;
    private final LeadRepository leadRepository;
    private final SandboxWebhookPlanner sandboxPlanner;
    private final VoiceCallingProperties properties;
    private final com.fms.hr_crm.tenant.voice.compliance.ComplianceService compliance;
    private final java.time.Clock clock;

    @Override
    public VoiceJobType type() {
        return VoiceJobType.DIAL_CALL;
    }

    @Override
    public JobOutcome handle(VoiceJob job) {
        var call = callRepository.findById(job.getReferenceId()).orElse(null);
        if (call == null || call.getStatus() != VoiceCallStatus.QUEUED) {
            return JobOutcome.done();
        }
        var config = configRepository.findByIdAndTenantId(call.getProviderConfigId(), call.getTenantId()).orElse(null);
        if (config == null || !config.isEnabled()) {
            stateService.finish(call.getId(), VoiceCallStatus.FAILED, "PROVIDER_DISABLED", "The provider configuration was removed or disabled");
            return JobOutcome.done();
        }
        var blocked = compliance.blockReason(call.getTenantId(), call.getPhoneE164(), clock.instant());
        if (blocked.isPresent()) {
            stateService.finish(call.getId(), VoiceCallStatus.CANCELLED, "COMPLIANCE", blocked.get());
            return JobOutcome.done();
        }
        var adapter = registry.getForCalling(call.getProviderType()); // CALLING_BLOCKED → onGiveUp marks the call failed
        long live = callRepository.countByProviderConfigIdAndStatusIn(config.getId(), VoiceCallStatus.LIVE_ON_PROVIDER);
        if (live >= config.getMaxConcurrentCalls()) {
            log.debug("Call {} waits: {} of {} concurrent calls in use", call.getId(), live, config.getMaxConcurrentCalls());
            return JobOutcome.runAgainAfter(CONCURRENCY_WAIT, "Waiting for a free call slot");
        }
        var variables = new LinkedHashMap<String, String>();
        leadRepository.findByIdAndTenantId(call.getLeadId(), call.getTenantId())
                .ifPresent(lead -> variables.put("lead_first_name", lead.getFirstName()));
        var context = configService.resolveContext(call.getTenantId(), config.getId());
        var request = new OutboundCallRequest(call.getId().toString(), call.getId().toString(), call.getPhoneE164(),
                call.getLanguage() == null ? null : VoiceLanguage.fromCode(call.getLanguage()).orElse(null), variables, null);

        var result = adapter.initiateCall(context, request);
        stateService.markDialed(call.getId(), result.providerCallId());
        jobQueue.enqueue(call.getTenantId(), VoiceJobType.POLL_CALL, call.getId(), null,
                Duration.ofSeconds(properties.pollIntervalSeconds()));
        sandboxPlanner.planDeliveries(call.getTenantId(), call.getId(), call.getProviderType(), result.providerCallId());
        return JobOutcome.done();
    }

    @Override
    public void onGiveUp(VoiceJob job, Exception cause) {
        String code = "DIAL_FAILED";
        String detail = "The provider could not place the call";
        if (cause instanceof ProviderException pe) {
            code = pe.getKind().name();
            detail = pe.getKind() == ProviderErrorKind.TIMEOUT_UNCERTAIN
                    ? "The provider did not confirm the call in time. It may still have been placed, so it was not retried."
                    : pe.getMessage();
        }
        stateService.finish(job.getReferenceId(), VoiceCallStatus.FAILED, code, detail);
    }
}
