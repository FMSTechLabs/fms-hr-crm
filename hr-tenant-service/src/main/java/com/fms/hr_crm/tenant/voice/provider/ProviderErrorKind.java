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
    CALLING_BLOCKED(false);

    private final boolean retryable;

    ProviderErrorKind(boolean retryable) {
        this.retryable = retryable;
    }

    public boolean isRetryable() {
        return retryable;
    }
}
