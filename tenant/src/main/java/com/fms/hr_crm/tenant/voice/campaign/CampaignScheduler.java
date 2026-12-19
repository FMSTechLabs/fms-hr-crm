package com.fms.hr_crm.tenant.voice.campaign;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Runs the campaign sweep on a timer; tests switch it off and run the sweep by hand. */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "voice.campaigns", name = "scheduler-enabled", havingValue = "true", matchIfMissing = true)
public class CampaignScheduler {

    private final CampaignSweep sweep;

    @Scheduled(fixedDelayString = "${voice.campaigns.tick:30s}", initialDelayString = "${voice.campaigns.initial-delay:45s}")
    public void tick() {
        sweep.run();
    }
}
