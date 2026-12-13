package com.fms.hr_crm.tenant.voice.service.webhook;

import com.fms.hr_crm.tenant.voice.exception.WebhookRejectedException;
import com.fms.hr_crm.tenant.voice.jobs.VoiceJobQueue;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceCall;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceWebhookEvent;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceCallEventSource;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceJobType;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceWebhookStatus;
import com.fms.hr_crm.tenant.voice.provider.ProviderException;
import com.fms.hr_crm.tenant.voice.provider.ProviderType;
import com.fms.hr_crm.tenant.voice.provider.VoiceProviderAdapter;
import com.fms.hr_crm.tenant.voice.provider.VoiceProviderRegistry;
import com.fms.hr_crm.tenant.voice.provider.model.NormalizedCallEvent;
import com.fms.hr_crm.tenant.voice.provider.model.ProviderContext;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallRepository;
import com.fms.hr_crm.tenant.voice.repository.VoiceProviderConfigRepository;
import com.fms.hr_crm.tenant.voice.repository.VoiceWebhookEventRepository;
import com.fms.hr_crm.tenant.voice.service.VoiceProviderConfigService;
import com.fms.hr_crm.tenant.voice.service.calls.VoiceCallStateService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Receives provider webhooks: verify → translate → store once (dedup key) → apply to the call.
 * <ul>
 *   <li>A redelivered webhook has the same dedup key and is acknowledged without doing anything.</li>
 *   <li>For providers that do not sign webhooks, the call is re-fetched from the provider's API and only
 *       that authoritative state is applied, so a forged webhook can at most trigger a status refresh.</li>
 *   <li>If the call is not known yet (webhook raced the dial response), the event is retried shortly.</li>
 * </ul>
 * The raw payload is kept only until the event is applied.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class VoiceWebhookService {

    static final Duration RETRY_DELAY = Duration.ofSeconds(5);
    static final int MAX_MATCH_ATTEMPTS = 6;

    private final VoiceProviderConfigRepository configRepository;
    private final VoiceProviderConfigService configService;
    private final VoiceProviderRegistry registry;
    private final VoiceWebhookEventRepository webhookRepository;
    private final VoiceCallRepository callRepository;
    private final VoiceCallStateService stateService;
    private final VoiceJobQueue jobQueue;
    private final Clock clock;

    /** Handles one webhook request. Returns how many new (non-duplicate) events it contained. */
    public WebhookReceipt receive(ProviderType providerType, UUID configId, String rawBody, Map<String, String> headers) {
        var config = configRepository.findById(configId)
                .filter(c -> c.getProviderType() == providerType)
                .orElseThrow(() -> new WebhookRejectedException("Unknown webhook target " + providerType + "/" + configId));
        var adapter = registry.find(providerType)
                .orElseThrow(() -> new WebhookRejectedException("No adapter for " + providerType));
        var context = configService.resolveContext(config.getTenantId(), configId);
        var verification = adapter.verifyWebhook(context, rawBody == null ? "" : rawBody, headers);
        if (!verification.valid()) {
            throw new WebhookRejectedException(providerType + " webhook for config " + configId + ": " + verification.reason());
        }
        var events = adapter.translateWebhook(context, rawBody, headers);
        int accepted = 0;
        int duplicates = 0;
        for (var event : events) {
            var stored = store(config.getTenantId(), providerType, configId, event, rawBody);
            if (stored.isEmpty()) {
                duplicates++;
                continue;
            }
            accepted++;
            process(stored.get(), event, adapter, context);
        }
        log.info("{} webhook for config {}: {} new event(s), {} duplicate(s)", providerType, configId, accepted, duplicates);
        return new WebhookReceipt(accepted, duplicates);
    }

    /** Retries a stored event that could not be applied earlier (used by the PROCESS_WEBHOOK job). */
    public boolean reprocess(UUID webhookEventId) {
        var stored = webhookRepository.findById(webhookEventId).orElse(null);
        if (stored == null || stored.getStatus() != VoiceWebhookStatus.PENDING) {
            return true;
        }
        var adapter = registry.find(stored.getProviderType()).orElse(null);
        if (adapter == null || stored.getPayload() == null) {
            markFailed(stored, "Nothing to reprocess");
            return true;
        }
        var context = configService.resolveContext(stored.getTenantId(), stored.getProviderConfigId());
        var event = adapter.translateWebhook(context, stored.getPayload(), Map.of()).stream()
                .filter(e -> e.dedupKey().equals(stored.getDedupKey()))
                .findFirst();
        if (event.isEmpty()) {
            markFailed(stored, "Event no longer found in payload");
            return true;
        }
        return process(stored, event.get(), adapter, context);
    }

    private Optional<VoiceWebhookEvent> store(UUID tenantId, ProviderType type, UUID configId, NormalizedCallEvent event, String rawBody) {
        if (webhookRepository.existsByProviderTypeAndDedupKey(type, event.dedupKey())) {
            return Optional.empty();
        }
        try {
            return Optional.of(webhookRepository.saveAndFlush(VoiceWebhookEvent.builder()
                    .tenantId(tenantId)
                    .providerType(type)
                    .providerConfigId(configId)
                    .dedupKey(event.dedupKey())
                    .providerCallId(event.providerCallId())
                    .eventType(event.type().name())
                    .status(VoiceWebhookStatus.PENDING)
                    .attempts(0)
                    .payload(rawBody)
                    .receivedAt(clock.instant())
                    .build()));
        } catch (DataIntegrityViolationException e) {
            return Optional.empty(); // the same event arrived concurrently
        }
    }

    /** Applies one stored event. Returns true when the event is settled (applied or given up). */
    private boolean process(VoiceWebhookEvent stored, NormalizedCallEvent event, VoiceProviderAdapter adapter, ProviderContext context) {
        stored.setAttempts(stored.getAttempts() + 1);
        var call = findCall(stored.getTenantId(), stored.getProviderType(), event);
        if (call.isEmpty()) {
            if (stored.getAttempts() >= MAX_MATCH_ATTEMPTS) {
                markFailed(stored, "No matching call");
                return true;
            }
            stored.setLastError("Call not known yet");
            webhookRepository.save(stored);
            jobQueue.enqueue(stored.getTenantId(), VoiceJobType.PROCESS_WEBHOOK, stored.getId(), null, RETRY_DELAY);
            return false;
        }
        var snapshot = event.snapshot();
        try {
            if (!adapter.capabilities().signedWebhooks() && event.providerCallId() != null) {
                snapshot = adapter.getCall(context, event.providerCallId());
            }
        } catch (ProviderException e) {
            if (e.isRetryable() && stored.getAttempts() < MAX_MATCH_ATTEMPTS) {
                stored.setLastError(e.getKind().name());
                webhookRepository.save(stored);
                jobQueue.enqueue(stored.getTenantId(), VoiceJobType.PROCESS_WEBHOOK, stored.getId(), null, RETRY_DELAY);
                return false;
            }
            markFailed(stored, "Could not confirm with provider: " + e.getKind());
            return true;
        }
        if (snapshot != null) {
            stateService.applySnapshot(call.get().getId(), snapshot, VoiceCallEventSource.WEBHOOK);
        }
        stored.setStatus(VoiceWebhookStatus.PROCESSED);
        stored.setProcessedAt(clock.instant());
        stored.setLastError(null);
        stored.setPayload(null); // keep no transcripts or numbers once applied
        webhookRepository.save(stored);
        return true;
    }

    private Optional<VoiceCall> findCall(UUID tenantId, ProviderType type, NormalizedCallEvent event) {
        if (event.providerCallId() != null) {
            var byProviderId = callRepository.findByProviderTypeAndProviderCallId(type, event.providerCallId())
                    .filter(c -> c.getTenantId().equals(tenantId));
            if (byProviderId.isPresent()) {
                return byProviderId;
            }
        }
        if (event.correlationId() != null) {
            try {
                return callRepository.findByIdAndTenantId(UUID.fromString(event.correlationId()), tenantId);
            } catch (IllegalArgumentException ignored) {
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    private void markFailed(VoiceWebhookEvent stored, String reason) {
        stored.setStatus(VoiceWebhookStatus.FAILED);
        stored.setLastError(reason);
        stored.setPayload(null);
        stored.setProcessedAt(clock.instant());
        webhookRepository.save(stored);
        log.warn("Webhook event {} could not be applied: {}", stored.getId(), reason);
    }

    public record WebhookReceipt(int accepted, int duplicates) {}
}
