package com.fms.hr_crm.ai.leads;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;

/** The JSON Claude must return for a lead (the API enforces this schema). */
public record LeadScoringOutput(
        @JsonProperty("score") @JsonPropertyDescription("0 to 100") int score,
        @JsonProperty("label") @JsonPropertyDescription("HOT, WARM or COLD") String label,
        @JsonProperty("reason") @JsonPropertyDescription("one or two short sentences") String reason,
        @JsonProperty("next_action") @JsonPropertyDescription("one short sentence") String nextAction,
        @JsonProperty("follow_up_in_days") @JsonPropertyDescription("0 to 30") int followUpInDays) {
}
