package com.fms.hr_crm.platform.plan;

/** What a plan unlocks. The server checks these; screens only hide what the server would refuse. */
public enum PlanFeature {
    /** Leads, clients, properties, appointments, deals, tasks. */
    CRM,
    REPORTS,
    CUSTOM_ROLES,
    AI_CALLING,
    AUDIT_HISTORY,
    API_ACCESS
}
