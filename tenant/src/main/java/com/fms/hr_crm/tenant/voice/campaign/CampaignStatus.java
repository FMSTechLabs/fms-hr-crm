package com.fms.hr_crm.tenant.voice.campaign;

/** DRAFT → RUNNING ⇄ PAUSED → STOPPED, or RUNNING → COMPLETED when every lead is done. */
public enum CampaignStatus {
    DRAFT, RUNNING, PAUSED, STOPPED, COMPLETED;

    public boolean finished() {
        return this == STOPPED || this == COMPLETED;
    }
}
