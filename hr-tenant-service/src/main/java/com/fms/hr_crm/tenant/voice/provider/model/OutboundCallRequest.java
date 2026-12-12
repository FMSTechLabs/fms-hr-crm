package com.fms.hr_crm.tenant.voice.provider.model;

import java.util.Map;

/**
 * Provider-independent request to place one outbound AI call.
 *
 * @param correlationId   the CRM's own call id, echoed back by providers that support metadata
 * @param idempotencyKey  same key → same call; protects against double-dialling on retries
 * @param toNumberE164    customer number in E.164 format (+91XXXXXXXXXX)
 * @param variables       non-sensitive values the agent may use (lead first name, enquiry, ...)
 */
public record OutboundCallRequest(
        String correlationId,
        String idempotencyKey,
        String toNumberE164,
        VoiceLanguage language,
        Map<String, String> variables,
        Integer maxDurationSeconds
) {
    public OutboundCallRequest {
        variables = variables == null ? Map.of() : Map.copyOf(variables);
    }

    /** Never print the full phone number or variables. */
    @Override
    public String toString() {
        return "OutboundCallRequest[correlationId=" + correlationId + ", to=" + PhoneNumbers.mask(toNumberE164)
                + ", language=" + language + "]";
    }
}
