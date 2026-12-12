package com.fms.hr_crm.tenant.voice.provider;

import com.fms.hr_crm.tenant.voice.config.VoiceProperties;
import com.fms.hr_crm.tenant.voice.provider.model.IntegrationStatus;
import com.fms.hr_crm.tenant.voice.provider.model.ProviderCapabilities;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Decides whether an adapter may place calls right now.
 * Sandbox mode allows only the mock provider; real providers also need an explicit live-calls switch.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ProviderUsagePolicy {

    private final VoiceProperties properties;

    /** Returns the reasons calling is blocked; an empty list means calls are allowed. */
    public List<String> blockingReasons(ProviderCapabilities capabilities) {
        var reasons = new ArrayList<String>();
        if (capabilities.status() == IntegrationStatus.PENDING) {
            reasons.add(capabilities.displayName() + " integration is pending: " + capabilities.statusNote());
        }
        if (capabilities.type() != ProviderType.MOCK) {
            if (properties.sandboxEnabled()) {
                reasons.add("Sandbox mode is on, so only the mock provider can place calls");
            } else if (!properties.liveCallsAuthorized()) {
                reasons.add("Live calls are not authorized (voice.outbound.live-calls-authorized=false)");
            }
        }
        return reasons;
    }

    public void assertCallingAllowed(ProviderCapabilities capabilities) {
        var reasons = blockingReasons(capabilities);
        if (!reasons.isEmpty()) {
            log.info("Calling blocked for provider {}: {}", capabilities.type(), reasons);
            var kind = capabilities.status() == IntegrationStatus.PENDING
                    ? ProviderErrorKind.INTEGRATION_PENDING
                    : ProviderErrorKind.CALLING_BLOCKED;
            throw new ProviderException(capabilities.type(), kind, String.join("; ", reasons));
        }
    }
}
