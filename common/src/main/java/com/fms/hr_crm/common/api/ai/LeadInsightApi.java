package com.fms.hr_crm.common.api.ai;

/**
 * Scores a lead and suggests the next step, using Claude. Implemented by the {@code ai} module.
 * Calls are slow: never call {@link #score} on a web request thread.
 */
public interface LeadInsightApi {

    /** False unless AI is switched on and a key is configured; {@link #score} then always throws. */
    boolean enabled();

    /** @throws AiUnavailableException when AI is off, the call fails or the answer cannot be used */
    LeadInsight score(LeadFacts facts);
}
