package com.fms.hr_crm.tenant.voice.controller;

import com.fms.hr_crm.tenant.voice.exception.WebhookRejectedException;
import com.fms.hr_crm.tenant.voice.provider.ProviderType;
import com.fms.hr_crm.tenant.voice.service.webhook.VoiceWebhookService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Public endpoint providers post call events to. There is no user JWT here: each provider's verification
 * scheme (signature, token, or re-fetching the call from the provider's API) decides what is trusted.
 * The URL carries the configuration id so the right tenant and secret are used.
 */
@RestController
@RequestMapping("/api/tenant/voice/webhooks")
@RequiredArgsConstructor
public class VoiceWebhookController {

    private final VoiceWebhookService webhookService;

    @PostMapping("/{provider}/{configId}")
    public ResponseEntity<Map<String, Object>> receive(@PathVariable String provider, @PathVariable UUID configId,
                                                       @RequestHeader Map<String, String> headers,
                                                       @RequestBody(required = false) String body) {
        ProviderType type;
        try {
            type = ProviderType.valueOf(provider.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new WebhookRejectedException("Unknown provider in webhook path");
        }
        var receipt = webhookService.receive(type, configId, body == null ? "" : body, new TreeMap<>(headers));
        return ResponseEntity.ok(Map.of("accepted", receipt.accepted(), "duplicates", receipt.duplicates()));
    }
}
