package com.fms.hr_crm.tenant.voice.jobs;

import com.fms.hr_crm.tenant.voice.model.entity.VoiceJob;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceJobType;
import com.fms.hr_crm.tenant.voice.service.webhook.VoiceWebhookService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Retries a stored webhook event; the webhook service schedules a further retry itself if still needed. */
@Component
@RequiredArgsConstructor
public class ProcessWebhookJobHandler implements VoiceJobHandler {

    private final VoiceWebhookService webhookService;

    @Override
    public VoiceJobType type() {
        return VoiceJobType.PROCESS_WEBHOOK;
    }

    @Override
    public JobOutcome handle(VoiceJob job) {
        webhookService.reprocess(job.getReferenceId());
        return JobOutcome.done();
    }
}
