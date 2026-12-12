package com.fms.hr_crm.tenant.voice.provider;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fms.hr_crm.tenant.voice.config.VoiceProperties;
import com.fms.hr_crm.tenant.voice.provider.bolna.BolnaVoiceProviderAdapter;
import com.fms.hr_crm.tenant.voice.provider.mock.MockVoiceProviderAdapter;
import com.fms.hr_crm.tenant.voice.provider.model.*;
import com.fms.hr_crm.tenant.voice.provider.retell.RetellVoiceProviderAdapter;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VoiceProviderRegistryTest {

    private final MockVoiceProviderAdapter mock = new MockVoiceProviderAdapter(Clock.systemUTC(), new ObjectMapper().findAndRegisterModules());

    private VoiceProviderRegistry registry(boolean sandbox, boolean live, VoiceProviderAdapter... adapters) {
        return new VoiceProviderRegistry(List.of(adapters), new ProviderUsagePolicy(new VoiceProperties(sandbox, live, null)));
    }

    @Test
    void rejectsTwoAdaptersForSameProvider() {
        assertThatThrownBy(() -> registry(true, false, mock, mock))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MOCK");
    }

    @Test
    void mockProviderCanCallInSandbox() {
        assertThat(registry(true, false, mock).getForCalling(ProviderType.MOCK)).isSameAs(mock);
    }

    @Test
    void pendingProviderIsNeverReturnedForCalling() {
        var reg = registry(false, true, mock, new BolnaVoiceProviderAdapter(org.mockito.Mockito.mock(com.fms.hr_crm.tenant.voice.provider.bolna.BolnaApiClient.class), new com.fasterxml.jackson.databind.ObjectMapper(), java.time.Clock.systemUTC()));
        assertThatThrownBy(() -> reg.getForCalling(ProviderType.BOLNA))
                .isInstanceOfSatisfying(ProviderException.class,
                        e -> assertThat(e.getKind()).isEqualTo(ProviderErrorKind.INTEGRATION_PENDING));
    }

    @Test
    void sandboxBlocksVerifiedRealProviders() {
        var reg = registry(true, true, new FakeAvailableAdapter());
        assertThatThrownBy(() -> reg.getForCalling(ProviderType.VAPI))
                .isInstanceOfSatisfying(ProviderException.class, e -> {
                    assertThat(e.getKind()).isEqualTo(ProviderErrorKind.CALLING_BLOCKED);
                    assertThat(e.getMessage()).contains("Sandbox");
                });
    }

    @Test
    void realProviderNeedsExplicitLiveCallAuthorization() {
        var blocked = registry(false, false, new FakeAvailableAdapter());
        assertThatThrownBy(() -> blocked.getForCalling(ProviderType.VAPI))
                .isInstanceOfSatisfying(ProviderException.class,
                        e -> assertThat(e.getMessage()).contains("not authorized"));

        var allowed = registry(false, true, new FakeAvailableAdapter());
        assertThat(allowed.getForCalling(ProviderType.VAPI).providerType()).isEqualTo(ProviderType.VAPI);
    }

    @Test
    void switchingProviderIsJustADifferentTypeLookup() {
        var reg = registry(false, true, mock, new FakeAvailableAdapter());
        assertThat(reg.getForCalling(ProviderType.MOCK)).isSameAs(mock);
        assertThat(reg.getForCalling(ProviderType.VAPI)).isInstanceOf(FakeAvailableAdapter.class);
    }

    @Test
    void unknownProviderIsNotSupported() {
        assertThatThrownBy(() -> registry(true, false, mock).getForCalling(ProviderType.GNANI))
                .isInstanceOfSatisfying(ProviderException.class,
                        e -> assertThat(e.getKind()).isEqualTo(ProviderErrorKind.NOT_SUPPORTED));
    }

    @Test
    void listsCapabilitiesInProviderOrder() {
        var reg = registry(true, false, new RetellVoiceProviderAdapter(), mock, new BolnaVoiceProviderAdapter(org.mockito.Mockito.mock(com.fms.hr_crm.tenant.voice.provider.bolna.BolnaApiClient.class), new com.fasterxml.jackson.databind.ObjectMapper(), java.time.Clock.systemUTC()));
        assertThat(reg.listCapabilities()).extracting(ProviderCapabilities::type)
                .containsExactly(ProviderType.MOCK, ProviderType.BOLNA, ProviderType.RETELL);
        assertThat(reg.isRegistered(ProviderType.SARVAM)).isFalse();
    }

    /** Stand-in for a verified real provider; registered as VAPI only for these tests. */
    private static final class FakeAvailableAdapter implements VoiceProviderAdapter {
        @Override public ProviderType providerType() { return ProviderType.VAPI; }
        @Override public ProviderCapabilities capabilities() {
            return new ProviderCapabilities(ProviderType.VAPI, "Fake", IntegrationStatus.AVAILABLE, "", Set.of(VoiceLanguage.HINDI),
                    Set.of(), false, false, false, false, List.of());
        }
        @Override public CallInitiationResult initiateCall(ProviderContext c, OutboundCallRequest r) { return null; }
        @Override public ProviderCallSnapshot getCall(ProviderContext c, String id) { return null; }
        @Override public void terminateCall(ProviderContext c, String id) { }
        @Override public WebhookVerification verifyWebhook(ProviderContext c, String b, Map<String, String> h) { return WebhookVerification.ok(); }
        @Override public List<NormalizedCallEvent> translateWebhook(ProviderContext c, String b, Map<String, String> h) { return List.of(); }
    }
}
