package com.fms.hr_crm.common.api.ai;

import java.util.List;
import java.util.UUID;

/**
 * What the CRM knows about a lead, without contact details: no name, phone number or email is sent to the AI.
 *
 * @param tenantId          for the audit log only
 * @param daysSinceCreated  how long the agency has had the lead
 * @param daysSinceContact  days since the last call, visit or note; null if never
 * @param notes             the agents' latest notes, newest first, already shortened
 * @param callSummaries     what the latest AI calls found out, newest first
 */
public record LeadFacts(UUID tenantId, String status, String source, String interestLevel, int aiCallCount,
                        long daysSinceCreated, Long daysSinceContact, int openTasks,
                        List<String> notes, List<String> callSummaries) {
}
