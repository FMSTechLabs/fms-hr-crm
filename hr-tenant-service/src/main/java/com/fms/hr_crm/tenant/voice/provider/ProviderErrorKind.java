package com.fms.hr_crm.tenant.voice.provider;

/** Normalized categories for provider failures. Only transient kinds are retried. */
public enum ProviderErrorKind {
    AUTHENTICATION(false),
    RATE_LIMITED(true),
    INVALID_NUMBER(false),
    UNAVAILABLE(true),
    BAD_REQUEST(false),
    NOT_SUPPORTED(false),
    INTEGRATION_PENDING(false),
    CALLING_BLOCKED(false),
    /**
     * The provider did not answer in time after a call request was sent, so the call may or may not have been
     * placed. Never retried automatically: a retry could ring the customer twice.
     */
    TIMEOUT_UNCERTAIN(false);

    private final boolean retryable;

    ProviderErrorKind(boolean retryable) {
        this.retryable = retryable;
    }

    public boolean isRetryable() {
        return retryable;
    }
}
