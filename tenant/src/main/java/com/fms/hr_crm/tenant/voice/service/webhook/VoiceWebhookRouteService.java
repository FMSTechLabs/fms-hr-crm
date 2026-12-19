package com.fms.hr_crm.tenant.voice.service.webhook;

import com.fms.hr_crm.tenant.voice.model.entity.VoiceWebhookRoute;
import com.fms.hr_crm.tenant.voice.repository.VoiceWebhookRouteRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

/**
 * Hands out the random route key for a provider configuration's webhook URL and maps an incoming key back to its
 * tenant and configuration. Keys are random (not derived from ids), so a URL cannot be guessed from another.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class VoiceWebhookRouteService {

    private final VoiceWebhookRouteRepository repository;
    private final Clock clock;

    /**
     * The route key of this configuration, created on first use. Runs in its own transaction so it can be created
     * while a read-only listing is building its response.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public UUID routeKeyFor(UUID tenantId, UUID configId) {
        return repository.findByConfigId(configId)
                .map(VoiceWebhookRoute::getRouteKey)
                .orElseGet(() -> create(tenantId, configId));
    }

    /** The tenant and configuration a webhook route key points at, if any. */
    @Transactional(readOnly = true)
    public Optional<VoiceWebhookRoute> find(UUID routeKey) {
        return repository.findById(routeKey);
    }

    private UUID create(UUID tenantId, UUID configId) {
        var route = new VoiceWebhookRoute();
        route.setRouteKey(UUID.randomUUID());
        route.setTenantId(tenantId);
        route.setConfigId(configId);
        route.setCreatedAt(clock.instant());
        repository.save(route);
        log.info("Webhook route created for voice config {} of tenant {}", configId, tenantId);
        return route.getRouteKey();
    }
}
