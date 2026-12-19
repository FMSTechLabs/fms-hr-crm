package com.fms.hr_crm.common.api.ai;

/** AI could not give an answer: switched off, not configured, the call failed or the answer was unusable. */
public class AiUnavailableException extends RuntimeException {

    public AiUnavailableException(String message) {
        super(message);
    }

    public AiUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
