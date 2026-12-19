package com.fms.hr_crm.tenant.voice.analytics;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** AI calling figures for a period, limited to the calls the person may see. */
public record VoiceAnalytics(LocalDate from, LocalDate to, String timezone, Totals totals, List<Count> byStatus,
                             List<Count> byOutcome, List<Day> daily, List<CampaignRow> campaigns) {

    /** Connected means the lead answered (status COMPLETED). Rates are percentages with one decimal. */
    public record Totals(long calls, long finished, long connected, BigDecimal connectRate, long avgTalkSeconds,
                         long talkMinutes, long hotOrAppointment, BigDecimal estimatedCost, String currency) {
    }

    public record Count(String key, long count) {
    }

    public record Day(LocalDate date, long calls, long connected) {
    }

    public record CampaignRow(UUID id, String name, long calls, long connected) {
    }
}
