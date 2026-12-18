package com.fms.hr_crm.tenant.voice.controller;

import com.fms.hr_crm.common.tenant.TenantContext;
import com.fms.hr_crm.tenant.voice.service.webhook.VoiceWebhookRouteService;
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
 * The URL ends in the configuration's random route key: it names the tenant and configuration, the event is handled
 * inside that tenant, and that configuration's secret verifies it. An unknown key is rejected before anything is read.
 */
@RestController
@RequestMapping("/api/tenant/voice/webhooks")
@RequiredArgsConstructor
public class VoiceWebhookController {

    private final VoiceWebhookService webhookService;
    private final VoiceWebhookRouteService routes;

    @PostMapping("/{provider}/{routeKey}")
    public ResponseEntity<Map<String, Object>> receive(@PathVariable String provider, @PathVariable UUID routeKey,
                                                       @RequestHeader Map<String, String> headers,
                                                       @RequestBody(required = false) String body) {
        ProviderType type;
        try {
            type = ProviderType.valueOf(provider.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new WebhookRejectedException("Unknown provider in webhook path");
        }
        var route = routes.find(routeKey)
                .orElseThrow(() -> new WebhookRejectedException("Unknown webhook target " + type + "/" + routeKey));
        var receipt = TenantContext.callAs(route.getTenantId(), () ->
                webhookService.receive(type, route.getConfigId(), body == null ? "" : body, new TreeMap<>(headers)));
        return ResponseEntity.ok(Map.of("accepted", receipt.accepted(), "duplicates", receipt.duplicates()));
    }
}
