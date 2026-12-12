package com.fms.hr_crm.tenant.voice.provider.pending;

import com.fms.hr_crm.tenant.voice.provider.ProviderErrorKind;
import com.fms.hr_crm.tenant.voice.provider.ProviderException;
import com.fms.hr_crm.tenant.voice.provider.VoiceProviderAdapter;
import com.fms.hr_crm.tenant.voice.provider.model.CallInitiationResult;
import com.fms.hr_crm.tenant.voice.provider.model.NormalizedCallEvent;
import com.fms.hr_crm.tenant.voice.provider.model.OutboundCallRequest;
import com.fms.hr_crm.tenant.voice.provider.model.ProviderCallSnapshot;
import com.fms.hr_crm.tenant.voice.provider.model.ProviderContext;
import com.fms.hr_crm.tenant.voice.provider.model.WebhookVerification;

import java.util.List;
import java.util.Map;

/**
 * Base for adapters whose API is not implemented yet. They advertise their (documented) capabilities
 * so admins can see and pre-configure them, but every operation fails with INTEGRATION_PENDING and
 * every webhook is rejected. Nothing here pretends a call succeeded.
 */
public abstract class PendingVoiceProviderAdapter implements VoiceProviderAdapter {

    @Override
    public CallInitiationResult initiateCall(ProviderContext context, OutboundCallRequest request) {
        throw pending();
    }

    @Override
    public ProviderCallSnapshot getCall(ProviderContext context, String providerCallId) {
        throw pending();
    }

    @Override
    public void terminateCall(ProviderContext context, String providerCallId) {
        throw pending();
    }

    @Override
    public WebhookVerification verifyWebhook(ProviderContext context, String rawBody, Map<String, String> headers) {
        return WebhookVerification.rejected(capabilities().displayName() + " integration is pending");
    }

    @Override
    public List<NormalizedCallEvent> translateWebhook(ProviderContext context, String rawBody, Map<String, String> headers) {
        throw pending();
    }

    private ProviderException pending() {
        return new ProviderException(providerType(), ProviderErrorKind.INTEGRATION_PENDING,
                capabilities().displayName() + " integration is pending: " + capabilities().statusNote());
    }
}
