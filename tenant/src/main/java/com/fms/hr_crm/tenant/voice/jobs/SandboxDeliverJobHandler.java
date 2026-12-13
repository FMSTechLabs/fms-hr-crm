package com.fms.hr_crm.tenant.voice.jobs;

import com.fms.hr_crm.tenant.voice.model.entity.VoiceJob;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceJobType;
import com.fms.hr_crm.tenant.voice.provider.ProviderType;
import com.fms.hr_crm.tenant.voice.provider.mock.MockVoiceProviderAdapter;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallRepository;
import com.fms.hr_crm.tenant.voice.service.VoiceProviderConfigService;
import com.fms.hr_crm.tenant.voice.service.webhook.VoiceWebhookService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** Sandbox only: renders one simulated event as a signed webhook and feeds it to the real webhook service. */
@Component
@RequiredArgsConstructor
@Slf4j
public class SandboxDeliverJobHandler implements VoiceJobHandler {

    private final VoiceCallRepository callRepository;
    private final MockVoiceProviderAdapter mockAdapter;
    private final VoiceProviderConfigService configService;
    private final VoiceWebhookService webhookService;

    @Override
    public VoiceJobType type() {
        return VoiceJobType.SANDBOX_DELIVER;
    }

    @Override
    public JobOutcome handle(VoiceJob job) {
        var call = callRepository.findById(job.getReferenceId()).orElse(null);
        if (call == null || call.getProviderType() != ProviderType.MOCK || call.getProviderCallId() == null) {
            return JobOutcome.done();
        }
        var event = mockAdapter.plannedEvents(call.getProviderCallId()).stream()
                .filter(e -> e.dedupKey().equals(job.getPayload()))
                .findFirst();
        if (event.isEmpty()) {
            return JobOutcome.done();
        }
        var context = configService.resolveContext(call.getTenantId(), call.getProviderConfigId());
        var webhook = mockAdapter.renderWebhook(context, event.get());
        webhookService.receive(ProviderType.MOCK, call.getProviderConfigId(), webhook.body(), webhook.headers());
        return JobOutcome.done();
    }
}
