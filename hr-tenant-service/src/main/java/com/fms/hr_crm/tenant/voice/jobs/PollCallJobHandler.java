package com.fms.hr_crm.tenant.voice.jobs;

import com.fms.hr_crm.tenant.voice.config.VoiceCallingProperties;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceJob;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceCallEventSource;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceCallStatus;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceJobType;
import com.fms.hr_crm.tenant.voice.provider.VoiceProviderRegistry;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallRepository;
import com.fms.hr_crm.tenant.voice.service.VoiceProviderConfigService;
import com.fms.hr_crm.tenant.voice.service.calls.VoiceCallStateService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;

/**
 * Fallback for late or lost webhooks: asks the provider for the call's status until it is final.
 * A call still unfinished after {@code pollGiveUpMinutes} is closed as FAILED/STATUS_UNKNOWN so it does
 * not block new calls to the lead forever.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PollCallJobHandler implements VoiceJobHandler {

    private final VoiceCallRepository callRepository;
    private final VoiceProviderRegistry registry;
    private final VoiceProviderConfigService configService;
    private final VoiceCallStateService stateService;
    private final VoiceCallingProperties properties;
    private final Clock clock;

    @Override
    public VoiceJobType type() {
        return VoiceJobType.POLL_CALL;
    }

    @Override
    public JobOutcome handle(VoiceJob job) {
        var call = callRepository.findById(job.getReferenceId()).orElse(null);
        if (call == null || call.getStatus().isTerminal() || call.getProviderCallId() == null) {
            return JobOutcome.done();
        }
        var startedAt = call.getDialedAt() != null ? call.getDialedAt() : call.getQueuedAt();
        if (startedAt != null && Duration.between(startedAt, clock.instant()).toMinutes() >= properties.pollGiveUpMinutes()) {
            stateService.finish(call.getId(), VoiceCallStatus.FAILED, "STATUS_UNKNOWN",
                    "No final status from the provider after " + properties.pollGiveUpMinutes() + " minutes");
            return JobOutcome.done();
        }
        var adapter = registry.find(call.getProviderType()).orElse(null);
        if (adapter == null) {
            return JobOutcome.done();
        }
        var snapshot = adapter.getCall(configService.resolveContext(call.getTenantId(), call.getProviderConfigId()), call.getProviderCallId());
        stateService.applySnapshot(call.getId(), snapshot, VoiceCallEventSource.POLL);
        var refreshed = callRepository.findById(call.getId()).orElse(call);
        return refreshed.getStatus().isTerminal()
                ? JobOutcome.done()
                : JobOutcome.runAgainAfter(Duration.ofSeconds(properties.pollIntervalSeconds()), "Call still in progress");
    }

    @Override
    public void onGiveUp(VoiceJob job, Exception cause) {
        stateService.finish(job.getReferenceId(), VoiceCallStatus.FAILED, "STATUS_UNAVAILABLE",
                "The call's status could not be read from the provider");
    }
}
