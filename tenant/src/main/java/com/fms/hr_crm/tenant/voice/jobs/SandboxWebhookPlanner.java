package com.fms.hr_crm.tenant.voice.jobs;

import com.fms.hr_crm.tenant.voice.model.enums.VoiceJobType;
import com.fms.hr_crm.tenant.voice.provider.ProviderType;
import com.fms.hr_crm.tenant.voice.provider.mock.MockVoiceProviderAdapter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.UUID;

/**
 * Sandbox only. A real provider calls our webhook by itself; the sandbox provider cannot, so after a sandbox
 * call is placed this schedules each simulated event to be delivered through the normal webhook path.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class SandboxWebhookPlanner {

    private final MockVoiceProviderAdapter mockAdapter;
    private final VoiceJobQueue jobQueue;
    private final Clock clock;

    public void planDeliveries(UUID tenantId, UUID callId, ProviderType type, String providerCallId) {
        if (type != ProviderType.MOCK) {
            return;
        }
        var now = clock.instant();
        var events = mockAdapter.plannedEvents(providerCallId);
        for (var event : events) {
            var delay = Duration.between(now, event.occurredAt());
            jobQueue.enqueue(tenantId, VoiceJobType.SANDBOX_DELIVER, callId, event.dedupKey(), delay.isNegative() ? Duration.ZERO : delay);
        }
        log.debug("Planned {} sandbox webhook deliveries for call {}", events.size(), callId);
    }
}
