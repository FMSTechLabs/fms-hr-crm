package com.fms.hr_crm.tenant.voice.service.webhook;

import com.fms.hr_crm.tenant.voice.exception.WebhookRejectedException;
import com.fms.hr_crm.tenant.voice.jobs.VoiceJobQueue;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceCall;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceProviderConfig;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceWebhookEvent;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceCallEventSource;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceJobType;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceWebhookStatus;
import com.fms.hr_crm.tenant.voice.provider.ProviderType;
import com.fms.hr_crm.tenant.voice.provider.VoiceProviderAdapter;
import com.fms.hr_crm.tenant.voice.provider.VoiceProviderRegistry;
import com.fms.hr_crm.tenant.voice.provider.model.*;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallRepository;
import com.fms.hr_crm.tenant.voice.repository.VoiceProviderConfigRepository;
import com.fms.hr_crm.tenant.voice.repository.VoiceWebhookEventRepository;
import com.fms.hr_crm.tenant.voice.service.VoiceProviderConfigService;
import com.fms.hr_crm.tenant.voice.service.calls.VoiceCallStateService;
import com.fms.hr_crm.tenant.voice.support.MutableClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class VoiceWebhookServiceTest {

    private final UUID tenant = UUID.randomUUID();
    private final UUID configId = UUID.randomUUID();
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-12T10:00:00Z"));
    private VoiceWebhookEventRepository webhookRepository;
    private VoiceCallRepository callRepository;
    private VoiceCallStateService stateService;
    private VoiceJobQueue jobQueue;
    private VoiceProviderAdapter adapter;
    private VoiceWebhookService service;

    private final ProviderCallSnapshot claimed = new ProviderCallSnapshot("exec-1", NormalizedCallStatus.COMPLETED,
            null, null, null, null, null, null, null, null, null, null);
    private final ProviderCallSnapshot authoritative = new ProviderCallSnapshot("exec-1", NormalizedCallStatus.RINGING,
            null, null, null, null, null, null, null, null, null, null);

    @BeforeEach
    void setUp() {
        var configRepository = mock(VoiceProviderConfigRepository.class);
        when(configRepository.findById(configId)).thenReturn(Optional.of(VoiceProviderConfig.builder()
                .id(configId).tenantId(tenant).providerType(ProviderType.BOLNA).build()));
        var configService = mock(VoiceProviderConfigService.class);
        when(configService.resolveContext(tenant, configId)).thenReturn(new ProviderContext(tenant, configId, null, "k",
                null, "a", null, Map.of(), null, null));
        adapter = mock(VoiceProviderAdapter.class);
        when(adapter.capabilities()).thenReturn(new ProviderCapabilities(ProviderType.BOLNA, "Bolna", IntegrationStatus.AVAILABLE,
                "", null, null, true, true, false, false, null));
        when(adapter.verifyWebhook(any(), any(), any())).thenReturn(WebhookVerification.ok());
        when(adapter.translateWebhook(any(), any(), any())).thenReturn(List.of(new NormalizedCallEvent("bolna:exec-1:completed:t",
                "exec-1", null, NormalizedEventType.STATUS_CHANGED, clock.instant(), claimed)));
        when(adapter.getCall(any(), eq("exec-1"))).thenReturn(authoritative);
        var registry = mock(VoiceProviderRegistry.class);
        when(registry.find(ProviderType.BOLNA)).thenReturn(Optional.of(adapter));
        webhookRepository = mock(VoiceWebhookEventRepository.class);
        when(webhookRepository.saveAndFlush(any())).thenAnswer(inv -> {
            VoiceWebhookEvent e = inv.getArgument(0);
            e.setId(UUID.randomUUID());
            return e;
        });
        callRepository = mock(VoiceCallRepository.class);
        stateService = mock(VoiceCallStateService.class);
        jobQueue = mock(VoiceJobQueue.class);
        service = new VoiceWebhookService(configRepository, configService, registry, webhookRepository, callRepository,
                stateService, jobQueue, clock);
    }

    @Test
    void unsignedProviderIsReCheckedWithItsApi() {
        var call = VoiceCall.builder().id(UUID.randomUUID()).tenantId(tenant).build();
        when(callRepository.findByProviderTypeAndProviderCallId(ProviderType.BOLNA, "exec-1")).thenReturn(Optional.of(call));

        var receipt = service.receive(ProviderType.BOLNA, configId, "{}", Map.of());

        assertThat(receipt.accepted()).isEqualTo(1);
        verify(stateService).applySnapshot(call.getId(), authoritative, VoiceCallEventSource.WEBHOOK);
        verify(stateService, never()).applySnapshot(any(), eq(claimed), any());
    }

    @Test
    void duplicateIsAcknowledgedWithoutWork() {
        when(webhookRepository.existsByProviderTypeAndDedupKey(ProviderType.BOLNA, "bolna:exec-1:completed:t")).thenReturn(true);
        var receipt = service.receive(ProviderType.BOLNA, configId, "{}", Map.of());
        assertThat(receipt.duplicates()).isEqualTo(1);
        verifyNoInteractions(stateService);
    }

    @Test
    void eventForUnknownCallIsRetriedLater() {
        service.receive(ProviderType.BOLNA, configId, "{}", Map.of());
        verify(jobQueue).enqueue(eq(tenant), eq(VoiceJobType.PROCESS_WEBHOOK), any(), isNull(), any());
        verifyNoInteractions(stateService);
    }

    @Test
    void rejectsWrongProviderOrFailedVerification() {
        assertThatThrownBy(() -> service.receive(ProviderType.MOCK, configId, "{}", Map.of()))
                .isInstanceOf(WebhookRejectedException.class);
        when(adapter.verifyWebhook(any(), any(), any())).thenReturn(WebhookVerification.rejected("bad token"));
        assertThatThrownBy(() -> service.receive(ProviderType.BOLNA, configId, "{}", Map.of()))
                .isInstanceOf(WebhookRejectedException.class);
    }

    @Test
    void reprocessAppliesStoredEventOnceCallIsKnown() {
        var stored = VoiceWebhookEvent.builder().id(UUID.randomUUID()).tenantId(tenant).providerType(ProviderType.BOLNA)
                .providerConfigId(configId).dedupKey("bolna:exec-1:completed:t").status(VoiceWebhookStatus.PENDING)
                .attempts(1).payload("{}").build();
        when(webhookRepository.findById(stored.getId())).thenReturn(Optional.of(stored));
        var call = VoiceCall.builder().id(UUID.randomUUID()).tenantId(tenant).build();
        when(callRepository.findByProviderTypeAndProviderCallId(ProviderType.BOLNA, "exec-1")).thenReturn(Optional.of(call));

        assertThat(service.reprocess(stored.getId())).isTrue();
        assertThat(stored.getStatus()).isEqualTo(VoiceWebhookStatus.PROCESSED);
        assertThat(stored.getPayload()).as("payload cleared after use").isNull();
    }
}
