package com.fms.hr_crm.tenant.voice.compliance;

import java.util.List;

/**
 * Calling rules as shown and saved. Times are "HH:mm" in the agency's time zone; days are MON..SUN.
 *
 * @param saved false while the agency uses the default hours
 */
public record CallingRulesView(String windowStart, String windowEnd, List<String> callingDays,
                               Integer recordingRetentionDays, Integer transcriptRetentionDays, String timeZone,
                               boolean saved, String summary) {
}
