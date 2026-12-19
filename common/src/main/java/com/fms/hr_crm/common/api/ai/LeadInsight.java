package com.fms.hr_crm.common.api.ai;

/**
 * The AI's view of a lead.
 *
 * @param score          0 (no chance) to 100 (ready to close)
 * @param label          HOT, WARM or COLD
 * @param reason         one or two sentences an agent can read
 * @param nextAction     the suggested next step
 * @param followUpInDays when to do it, 0 to 30 days from now
 */
public record LeadInsight(int score, String label, String reason, String nextAction, int followUpInDays) {
}
