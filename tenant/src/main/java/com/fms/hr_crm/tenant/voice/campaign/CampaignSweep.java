package com.fms.hr_crm.tenant.voice.campaign;

import com.fms.hr_crm.common.api.platform.TenantDirectoryApi;
import com.fms.hr_crm.common.tenant.TenantExecutor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** Moves every running campaign of every active agency on. One campaign failing does not stop the rest. */
@Service
@RequiredArgsConstructor
@Slf4j
public class CampaignSweep {

    private final TenantDirectoryApi tenants;
    private final TenantExecutor executor;
    private final CampaignRunner runner;

    /** Returns how many calls were queued. */
    public int run() {
        int queued = 0;
        for (var tenantId : tenants.listActiveTenantIds()) {
            try {
                for (var campaignId : executor.callAs(tenantId, () -> runner.runningCampaignIds(tenantId))) {
                    try {
                        queued += executor.callAs(tenantId, () -> runner.run(tenantId, campaignId));
                    } catch (RuntimeException e) {
                        log.error("Campaign {} of tenant {} could not run: {}", campaignId, tenantId, e.toString());
                    }
                }
            } catch (RuntimeException e) {
                log.error("Campaigns of tenant {} could not be read: {}", tenantId, e.toString());
            }
        }
        return queued;
    }
}
