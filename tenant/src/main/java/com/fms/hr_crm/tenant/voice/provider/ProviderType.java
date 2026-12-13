package com.fms.hr_crm.tenant.voice.provider;

/**
 * Every AI voice provider the CRM knows about. Adding a provider means adding a value here
 * plus a {@link VoiceProviderAdapter} implementation in its own package; no business code changes.
 */
public enum ProviderType {
    MOCK,
    BOLNA,
    SARVAM,
    VAPI,
    RETELL,
    GNANI
}
