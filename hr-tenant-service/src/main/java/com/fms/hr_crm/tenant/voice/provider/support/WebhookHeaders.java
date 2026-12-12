package com.fms.hr_crm.tenant.voice.provider.support;

import java.util.Map;
import java.util.Optional;

/** Case-insensitive header lookup (servlet containers and proxies differ in header casing). */
public final class WebhookHeaders {

    private WebhookHeaders() {}

    public static Optional<String> get(Map<String, String> headers, String name) {
        if (headers == null) {
            return Optional.empty();
        }
        return headers.entrySet().stream()
                .filter(e -> e.getKey() != null && e.getKey().equalsIgnoreCase(name))
                .map(Map.Entry::getValue)
                .findFirst();
    }
}
