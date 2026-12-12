package com.fms.hr_crm.tenant.voice.provider.pending;

import com.fms.hr_crm.tenant.voice.provider.ProviderErrorKind;
import com.fms.hr_crm.tenant.voice.provider.ProviderException;
import com.fms.hr_crm.tenant.voice.provider.ProviderType;
import com.fms.hr_crm.tenant.voice.provider.VoiceProviderAdapter;
import com.fms.hr_crm.tenant.voice.provider.bolna.BolnaVoiceProviderAdapter;
import com.fms.hr_crm.tenant.voice.provider.gnani.GnaniVoiceProviderAdapter;
import com.fms.hr_crm.tenant.voice.provider.model.*;
import com.fms.hr_crm.tenant.voice.provider.retell.RetellVoiceProviderAdapter;
import com.fms.hr_crm.tenant.voice.provider.sarvam.SarvamVoiceProviderAdapter;
import com.fms.hr_crm.tenant.voice.provider.vapi.VapiVoiceProviderAdapter;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Each real-provider adapter is tested on its own: pending adapters must never fake a successful call. */
class PendingVoiceProviderAdaptersTest {

    private static final ProviderContext CTX = new ProviderContext(UUID.randomUUID(), UUID.randomUUID(),
            null, "key", "secret", null, null, Map.of(), null, null);
    private static final OutboundCallRequest REQUEST = new OutboundCallRequest("c", "k", "+919000000001",
            VoiceLanguage.HINDI, Map.of(), 300);

    static Stream<VoiceProviderAdapter> adapters() {
        return Stream.of(new BolnaVoiceProviderAdapter(), new SarvamVoiceProviderAdapter(), new VapiVoiceProviderAdapter(),
                new RetellVoiceProviderAdapter(), new GnaniVoiceProviderAdapter());
    }

    @ParameterizedTest
    @MethodSource("adapters")
    void isMarkedPendingWithDocumentation(VoiceProviderAdapter adapter) {
        var caps = adapter.capabilities();
        assertThat(caps.type()).isEqualTo(adapter.providerType()).isNotEqualTo(ProviderType.MOCK);
        assertThat(caps.status()).isEqualTo(IntegrationStatus.PENDING);
        assertThat(caps.statusNote()).isNotBlank();
        assertThat(caps.documentationUrls()).isNotEmpty().allMatch(u -> u.startsWith("https://"));
    }

    @ParameterizedTest
    @MethodSource("adapters")
    void everyOperationFailsAsPending(VoiceProviderAdapter adapter) {
        assertPending(() -> adapter.initiateCall(CTX, REQUEST));
        assertPending(() -> adapter.getCall(CTX, "id"));
        assertPending(() -> adapter.terminateCall(CTX, "id"));
        assertPending(() -> adapter.translateWebhook(CTX, "{}", Map.of()));
        assertThat(adapter.verifyWebhook(CTX, "{}", Map.of()).valid()).isFalse();
    }

    @ParameterizedTest
    @MethodSource("adapters")
    void claimsNoUnverifiedLanguages(VoiceProviderAdapter adapter) {
        assertThat(adapter.supportsLanguage(VoiceLanguage.HINDI)).isFalse();
    }

    private static void assertPending(Runnable call) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(ProviderException.class,
                e -> assertThat(e.getKind()).isEqualTo(ProviderErrorKind.INTEGRATION_PENDING));
    }
}
