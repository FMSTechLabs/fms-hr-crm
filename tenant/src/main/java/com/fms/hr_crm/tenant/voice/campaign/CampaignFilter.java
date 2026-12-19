package com.fms.hr_crm.tenant.voice.campaign;

import com.fms.hr_crm.tenant.model.enums.LeadStatus;

import java.util.List;
import java.util.UUID;

/**
 * Which leads a campaign calls. Explicit {@code leadIds} (from a selection on the Leads page) or a filter; all set
 * conditions must hold. Only leads the person may see are ever included.
 */
public record CampaignFilter(List<UUID> leadIds, List<LeadStatus> statuses, String source, List<String> interestLevels,
                             UUID assignedAgentId, Boolean neverCalled) {
}
