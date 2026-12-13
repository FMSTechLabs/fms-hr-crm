package com.fms.hr_crm.tenant.voice.service.webhook;

import com.fms.hr_crm.tenant.voice.config.VoiceProperties;
import com.fms.hr_crm.tenant.voice.provider.ProviderType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.UUID;

/** Builds the public webhook URL a tenant pastes into the provider's dashboard (one URL per configuration). */
@Component
@RequiredArgsConstructor
public class VoiceWebhookUrls {

    public static final String PATH_PREFIX = "/api/tenant/voice/webhooks/";

    private final VoiceProperties properties;

    public String forConfig(ProviderType type, UUID configId) {
        var base = properties.publicWebhookBaseUrl() == null ? "" : properties.publicWebhookBaseUrl();
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + PATH_PREFIX + type.name().toLowerCase(Locale.ROOT) + "/" + configId;
    }
}
