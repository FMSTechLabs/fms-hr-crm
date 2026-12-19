package com.fms.hr_crm.tenant.reports;

import java.util.Locale;

/** The reports an agency can run. */
public enum ReportType {
    PIPELINE("Lead pipeline", "Leads added in the period, by status."),
    LEAD_SOURCES("Lead sources", "Leads added in the period, by source, and how many were won."),
    DEALS("Deals and commission", "Deals per agent: open and under contract by when they were added, won and lost by when they closed."),
    AGENT_ACTIVITY("Agent activity", "Work per agent in the period: leads, clients, appointments, tasks and AI calls."),
    AI_CALL_OUTCOMES("AI call results", "Finished AI calls in the period: what answered calls found out, and why the others did not connect.");

    private final String title;
    private final String description;

    ReportType(String title, String description) {
        this.title = title;
        this.description = description;
    }

    public String title() {
        return title;
    }

    public String description() {
        return description;
    }

    public static ReportType parse(String value) {
        try {
            return valueOf(value.strip().toUpperCase(Locale.ROOT).replace('-', '_'));
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Unknown report '" + value + "'");
        }
    }
}
