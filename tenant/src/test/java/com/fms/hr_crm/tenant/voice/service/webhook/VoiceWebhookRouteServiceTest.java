package com.fms.hr_crm.tenant.voice.service.webhook;

import com.fms.hr_crm.tenant.voice.model.entity.VoiceWebhookRoute;
import com.fms.hr_crm.tenant.voice.repository.VoiceWebhookRouteRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class VoiceWebhookRouteServiceTest {

    private final VoiceWebhookRouteRepository repository = mock(VoiceWebhookRouteRepository.class);
    private final VoiceWebhookRouteService service = new VoiceWebhookRouteService(repository,
            Clock.fixed(Instant.parse("2026-12-18T10:00:00Z"), ZoneOffset.UTC));
    private final UUID tenantId = UUID.randomUUID();
    private final UUID configId = UUID.randomUUID();

    @Test
    void aNewConfigurationGetsARandomKeyUnrelatedToItsId() {
        var key = service.routeKeyFor(tenantId, configId);

        var saved = ArgumentCaptor.forClass(VoiceWebhookRoute.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getRouteKey()).isEqualTo(key).isNotEqualTo(configId);
        assertThat(saved.getValue().getTenantId()).isEqualTo(tenantId);
        assertThat(saved.getValue().getConfigId()).isEqualTo(configId);
    }

    @Test
    void anExistingRouteKeepsItsKey() {
        var route = new VoiceWebhookRoute();
        route.setRouteKey(UUID.randomUUID());
        when(repository.findByConfigId(configId)).thenReturn(Optional.of(route));

        assertThat(service.routeKeyFor(tenantId, configId)).isEqualTo(route.getRouteKey());
        verify(repository, never()).save(any());
    }

    @Test
    void findLooksTheKeyUp() {
        var key = UUID.randomUUID();
        assertThat(service.find(key)).isEmpty();
        verify(repository).findById(key);
    }
}
