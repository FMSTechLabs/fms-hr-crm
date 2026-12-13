package com.fms.hr_crm.tenant.voice.provider;

import com.fms.hr_crm.tenant.voice.provider.model.ProviderCapabilities;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Registry of every {@link VoiceProviderAdapter} bean. Business code asks the registry for an adapter
 * by {@link ProviderType} (taken from configuration data), never for a concrete class.
 */
@Component
@Slf4j
public class VoiceProviderRegistry {

    private final Map<ProviderType, VoiceProviderAdapter> adapters;
    private final ProviderUsagePolicy usagePolicy;

    public VoiceProviderRegistry(List<VoiceProviderAdapter> adapterBeans, ProviderUsagePolicy usagePolicy) {
        this.usagePolicy = usagePolicy;
        this.adapters = new EnumMap<>(ProviderType.class);
        for (var adapter : adapterBeans) {
            var previous = adapters.putIfAbsent(adapter.providerType(), adapter);
            if (previous != null) {
                throw new IllegalStateException("Two adapters registered for provider " + adapter.providerType());
            }
        }
        log.info("Voice provider adapters registered: {}", adapters.keySet());
    }

    public Optional<VoiceProviderAdapter> find(ProviderType type) {
        return Optional.ofNullable(adapters.get(type));
    }

    public boolean isRegistered(ProviderType type) {
        return adapters.containsKey(type);
    }

    /** Returns the adapter only if it may place calls now (verified integration, sandbox/live rules). */
    public VoiceProviderAdapter getForCalling(ProviderType type) {
        var adapter = find(type).orElseThrow(() -> new ProviderException(type, ProviderErrorKind.NOT_SUPPORTED,
                "No adapter is registered for provider " + type));
        usagePolicy.assertCallingAllowed(adapter.capabilities());
        return adapter;
    }

    public List<ProviderCapabilities> listCapabilities() {
        return adapters.values().stream()
                .map(VoiceProviderAdapter::capabilities)
                .sorted(Comparator.comparing(ProviderCapabilities::type))
                .toList();
    }
}
