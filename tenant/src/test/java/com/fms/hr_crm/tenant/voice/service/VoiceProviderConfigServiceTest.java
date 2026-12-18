package com.fms.hr_crm.tenant.voice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fms.hr_crm.tenant.voice.config.VoiceProperties;
import com.fms.hr_crm.tenant.voice.credentials.EnvironmentCredentialResolver;
import com.fms.hr_crm.tenant.voice.exception.VoiceResourceNotFoundException;
import com.fms.hr_crm.tenant.voice.model.dto.request.CreateVoiceProviderConfigRequest;
import com.fms.hr_crm.tenant.voice.model.dto.request.UpdateVoiceProviderConfigRequest;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceProviderConfig;
import com.fms.hr_crm.tenant.voice.model.enums.CallerNumberPurpose;
import com.fms.hr_crm.tenant.voice.model.enums.TelephonyProvider;
import com.fms.hr_crm.tenant.voice.provider.ProviderType;
import com.fms.hr_crm.tenant.voice.provider.ProviderUsagePolicy;
import com.fms.hr_crm.tenant.voice.provider.VoiceProviderRegistry;
import com.fms.hr_crm.tenant.voice.provider.bolna.BolnaApiClient;
import com.fms.hr_crm.tenant.voice.provider.bolna.BolnaVoiceProviderAdapter;
import com.fms.hr_crm.tenant.voice.service.webhook.VoiceWebhookRouteService;
import com.fms.hr_crm.tenant.voice.service.webhook.VoiceWebhookUrls;
import com.fms.hr_crm.tenant.voice.provider.mock.MockVoiceProviderAdapter;
import com.fms.hr_crm.tenant.voice.provider.model.IntegrationStatus;
import com.fms.hr_crm.tenant.voice.repository.VoiceProviderConfigRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class VoiceProviderConfigServiceTest {

    private static final UUID TENANT = UUID.randomUUID();
    private static final UUID ROUTE_KEY = UUID.randomUUID();
    private final VoiceWebhookRouteService routes = mock(VoiceWebhookRouteService.class);

    private VoiceProviderConfigRepository repository;
    private VoiceProviderConfigService service;

    @BeforeEach
    void setUp() {
        repository = mock(VoiceProviderConfigRepository.class);
        when(routes.routeKeyFor(any(), any())).thenReturn(ROUTE_KEY);
        when(repository.save(any())).thenAnswer(inv -> {
            VoiceProviderConfig c = inv.getArgument(0);
            if (c.getId() == null) c.setId(UUID.randomUUID());
            return c;
        });
        var objectMapper = new ObjectMapper().findAndRegisterModules();
        var policy = new ProviderUsagePolicy(new VoiceProperties(true, false, null));
        var registry = new VoiceProviderRegistry(List.of(
                new MockVoiceProviderAdapter(Clock.systemUTC(), objectMapper), new BolnaVoiceProviderAdapter(mock(BolnaApiClient.class), objectMapper, Clock.systemUTC()),
                new com.fms.hr_crm.tenant.voice.provider.sarvam.SarvamVoiceProviderAdapter()), policy);
        var resolver = new EnvironmentCredentialResolver(new MockEnvironment()
                .withProperty("VOICE_BOLNA_API_KEY", "secret-value")
                .withProperty("VOICE_MOCK_WEBHOOK_SECRET", "whsec"));
        service = new VoiceProviderConfigService(repository, registry, policy, resolver, objectMapper,
                new VoiceWebhookUrls(new VoiceProperties(true, false, "https://crm.example.test"), routes));
    }

    private static CreateVoiceProviderConfigRequest create(ProviderType type, String credentialRef, Map<String, String> settings, Boolean isDefault) {
        return new CreateVoiceProviderConfigRequest("Main " + type, type, TelephonyProvider.EXOTEL, null, credentialRef, null,
                "agent-1", "+911400000000", CallerNumberPurpose.SERVICE, settings, true, isDefault, null, null, null, null);
    }

    @Test
    void createsConfigWithoutExposingSecrets() {
        var response = service.createConfig(TENANT, create(ProviderType.BOLNA, "VOICE_BOLNA_API_KEY", Map.of("region", "in"), false));
        assertThat(response.credentialRef()).isEqualTo("VOICE_BOLNA_API_KEY");
        assertThat(response.credentialConfigured()).isTrue();
        assertThat(response.integrationStatus()).isEqualTo(IntegrationStatus.AVAILABLE);
        assertThat(response.webhookUrl()).isEqualTo("https://crm.example.test/api/tenant/voice/webhooks/bolna/" + ROUTE_KEY);
        verify(routes).routeKeyFor(TENANT, response.id());
        assertThat(response.settings()).containsEntry("region", "in");
        assertThat(response.toString()).doesNotContain("secret-value");
    }

    @Test
    void rejectsDuplicateNames() {
        when(repository.existsByTenantIdAndNameIgnoreCase(TENANT, "Main BOLNA")).thenReturn(true);
        assertThatThrownBy(() -> service.createConfig(TENANT, create(ProviderType.BOLNA, null, null, false)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void rejectsSecretsInPlainSettingsAndForeignCredentialReferences() {
        assertThatThrownBy(() -> service.createConfig(TENANT, create(ProviderType.BOLNA, null, Map.of("apiKey", "x"), false)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("looks like a secret");
        assertThatThrownBy(() -> service.createConfig(TENANT, create(ProviderType.BOLNA, "JWT_SECRET", null, false)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("VOICE_");
    }

    @Test
    void makingAConfigDefaultClearsThePreviousDefault() {
        var previous = VoiceProviderConfig.builder().id(UUID.randomUUID()).tenantId(TENANT).name("Old")
                .providerType(ProviderType.MOCK).defaultConfig(true).build();
        when(repository.findAllByTenantIdAndDefaultConfigTrue(TENANT)).thenReturn(List.of(previous));

        var created = service.createConfig(TENANT, create(ProviderType.MOCK, null, null, true));

        assertThat(created.defaultConfig()).isTrue();
        assertThat(previous.isDefaultConfig()).isFalse();
        verify(repository).save(previous);
    }

    @Test
    void updateChangesOnlyGivenFields() {
        var id = UUID.randomUUID();
        var existing = VoiceProviderConfig.builder().id(id).tenantId(TENANT).name("Sandbox")
                .providerType(ProviderType.MOCK).maxConcurrentCalls(5).build();
        when(repository.findByIdAndTenantId(id, TENANT)).thenReturn(Optional.of(existing));

        var updated = service.updateConfig(TENANT, id, new UpdateVoiceProviderConfigRequest(null, null, null, null, null,
                null, null, null, null, true, null, 20, null, null, null));

        assertThat(updated.name()).isEqualTo("Sandbox");
        assertThat(updated.enabled()).isTrue();
        assertThat(updated.maxConcurrentCalls()).isEqualTo(20);
    }

    @Test
    void otherTenantsConfigsAreNotFound() {
        var id = UUID.randomUUID();
        when(repository.findByIdAndTenantId(id, TENANT)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getConfig(TENANT, id)).isInstanceOf(VoiceResourceNotFoundException.class);
        assertThatThrownBy(() -> service.deleteConfig(TENANT, id)).isInstanceOf(VoiceResourceNotFoundException.class);
    }

    @Test
    void readinessExplainsWhyAPendingProviderCannotCall() {
        var id = UUID.randomUUID();
        var config = VoiceProviderConfig.builder().id(id).tenantId(TENANT).name("Sarvam")
                .providerType(ProviderType.SARVAM).credentialRef("VOICE_MISSING").build();
        when(repository.findByIdAndTenantId(id, TENANT)).thenReturn(Optional.of(config));

        var readiness = service.checkReadiness(TENANT, id);

        assertThat(readiness.ready()).isFalse();
        assertThat(readiness.issues()).anyMatch(i -> i.contains("pending"))
                .anyMatch(i -> i.contains("Sandbox"))
                .anyMatch(i -> i.contains("disabled"))
                .anyMatch(i -> i.contains("VOICE_MISSING"))
                .anyMatch(i -> i.contains("caller number"));
    }

    @Test
    void enabledMockConfigWithWebhookSecretIsReady() {
        var id = UUID.randomUUID();
        var config = VoiceProviderConfig.builder().id(id).tenantId(TENANT).name("Sandbox")
                .providerType(ProviderType.MOCK).enabled(true).webhookSecretRef("VOICE_MOCK_WEBHOOK_SECRET").build();
        when(repository.findByIdAndTenantId(id, TENANT)).thenReturn(Optional.of(config));

        assertThat(service.checkReadiness(TENANT, id).ready()).isTrue();
    }

    @Test
    void resolveContextLooksUpSecretsAndMasksThemInToString() {
        var id = UUID.randomUUID();
        var config = VoiceProviderConfig.builder().id(id).tenantId(TENANT).name("Bolna").providerType(ProviderType.BOLNA)
                .credentialRef("VOICE_BOLNA_API_KEY").settingsJson("{\"region\":\"in\"}").build();
        when(repository.findByIdAndTenantId(id, TENANT)).thenReturn(Optional.of(config));

        var ctx = service.resolveContext(TENANT, id);

        assertThat(ctx.apiKey()).isEqualTo("secret-value");
        assertThat(ctx.settings()).containsEntry("region", "in");
        assertThat(ctx.toString()).doesNotContain("secret-value");
    }

    @Test
    void listsAllRegisteredProviderTypes() {
        assertThat(service.listProviderTypes()).extracting(t -> t.type())
                .containsExactly(ProviderType.MOCK, ProviderType.BOLNA, ProviderType.SARVAM);
    }
}
