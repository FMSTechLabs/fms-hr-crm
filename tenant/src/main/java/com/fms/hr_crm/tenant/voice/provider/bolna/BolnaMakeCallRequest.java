package com.fms.hr_crm.tenant.voice.provider.bolna;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Map;

/**
 * Body of Bolna's POST /call, using only documented fields. Bolna's own retry_config is not sent: retries
 * are decided by the CRM so a customer is never rung twice by two retry mechanisms.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record BolnaMakeCallRequest(
        @JsonProperty("agent_id") String agentId,
        @JsonProperty("recipient_phone_number") String recipientPhoneNumber,
        @JsonProperty("from_phone_number") String fromPhoneNumber,
        @JsonProperty("user_data") Map<String, String> userData
) {
    @Override
    public String toString() {
        return "BolnaMakeCallRequest[agentId=" + agentId + ", recipient=****]";
    }
}
