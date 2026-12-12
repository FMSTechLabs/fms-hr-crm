package com.fms.hr_crm.tenant.voice.provider;

import lombok.Getter;

/**
 * The only exception type adapters may let escape. Provider SDK / HTTP errors must be
 * translated into one of the {@link ProviderErrorKind}s, without secrets or customer data in the message.
 */
@Getter
public class ProviderException extends RuntimeException {

    private final ProviderType provider;
    private final ProviderErrorKind kind;

    public ProviderException(ProviderType provider, ProviderErrorKind kind, String message) {
        super(message);
        this.provider = provider;
        this.kind = kind;
    }

    public ProviderException(ProviderType provider, ProviderErrorKind kind, String message, Throwable cause) {
        super(message, cause);
        this.provider = provider;
        this.kind = kind;
    }

    public boolean isRetryable() {
        return kind.isRetryable();
    }
}
