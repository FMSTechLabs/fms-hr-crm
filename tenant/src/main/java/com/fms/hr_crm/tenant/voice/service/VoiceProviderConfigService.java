package com.fms.hr_crm.tenant.voice.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fms.hr_crm.tenant.voice.credentials.CredentialResolver;
import com.fms.hr_crm.tenant.voice.exception.VoiceResourceNotFoundException;
import com.fms.hr_crm.tenant.voice.model.dto.request.CreateVoiceProviderConfigRequest;
import com.fms.hr_crm.tenant.voice.model.dto.request.UpdateVoiceProviderConfigRequest;
import com.fms.hr_crm.tenant.voice.model.dto.response.ProviderReadinessResponse;
import com.fms.hr_crm.tenant.voice.model.dto.response.ProviderTypeResponse;
import com.fms.hr_crm.tenant.voice.model.dto.response.VoiceProviderConfigResponse;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceProviderConfig;
import com.fms.hr_crm.tenant.voice.provider.ProviderType;
import com.fms.hr_crm.tenant.voice.provider.ProviderUsagePolicy;
import com.fms.hr_crm.tenant.voice.provider.VoiceProviderRegistry;
import com.fms.hr_crm.tenant.voice.provider.model.IntegrationStatus;
import com.fms.hr_crm.tenant.voice.provider.model.ProviderCapabilities;
import com.fms.hr_crm.tenant.voice.provider.model.ProviderContext;
import com.fms.hr_crm.tenant.voice.repository.VoiceProviderConfigRepository;
import com.fms.hr_crm.tenant.voice.service.webhook.VoiceWebhookUrls;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Manages a tenant's AI voice provider configurations. Secrets are only ever referenced by name;
 * they are resolved from the environment when an adapter needs them ({@link #resolveContext}).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class VoiceProviderConfigService {

    /** Settings are non-secret options; anything that looks like a secret must go through a credential reference. */
    private static final Pattern SECRET_LIKE_KEY = Pattern.compile(".*(key|secret|token|password|passwd|auth).*");
    private static final TypeReference<Map<String, String>> SETTINGS_TYPE = new TypeReference<>() {};

    private final VoiceProviderConfigRepository repository;
    private final VoiceProviderRegistry registry;
    private final ProviderUsagePolicy usagePolicy;
    private final CredentialResolver credentialResolver;
    private final ObjectMapper objectMapper;
    private final VoiceWebhookUrls webhookUrls;

    public List<ProviderTypeResponse> listProviderTypes() {
        return registry.listCapabilities().stream().map(ProviderTypeResponse::from).toList();
    }

    public List<VoiceProviderConfigResponse> listConfigs(UUID tenantId) {
        log.debug("Listing voice provider configs for tenant {}", tenantId);
        return repository.findAllByTenantIdOrderByCreatedAtAsc(tenantId).stream().map(this::toResponse).toList();
    }

    public VoiceProviderConfigResponse getConfig(UUID tenantId, UUID configId) {
        return toResponse(findOrThrow(tenantId, configId));
    }

    @Transactional
    public VoiceProviderConfigResponse createConfig(UUID tenantId, CreateVoiceProviderConfigRequest request) {
        if (!registry.isRegistered(request.providerType())) {
            throw new IllegalArgumentException("Unsupported provider type: " + request.providerType());
        }
        var name = request.name().trim();
        if (repository.existsByTenantIdAndNameIgnoreCase(tenantId, name)) {
            throw new IllegalStateException("A provider configuration named '" + name + "' already exists");
        }
        var config = VoiceProviderConfig.builder()
                .tenantId(tenantId)
                .name(name)
                .providerType(request.providerType())
                .telephonyProvider(request.telephonyProvider())
                .baseUrl(request.baseUrl())
                .credentialRef(validReference(request.credentialRef()))
                .webhookSecretRef(validReference(request.webhookSecretRef()))
                .providerAgentId(request.providerAgentId())
                .fromNumber(request.fromNumber())
                .callerNumberPurpose(request.callerNumberPurpose())
                .settingsJson(writeSettings(request.settings()))
                .enabled(Boolean.TRUE.equals(request.enabled()))
                .defaultConfig(Boolean.TRUE.equals(request.defaultConfig()))
                .build();
        if (request.maxConcurrentCalls() != null) config.setMaxConcurrentCalls(request.maxConcurrentCalls());
        if (request.requestsPerSecond() != null) config.setRequestsPerSecond(request.requestsPerSecond());
        if (request.connectTimeoutMs() != null) config.setConnectTimeoutMs(request.connectTimeoutMs());
        if (request.readTimeoutMs() != null) config.setReadTimeoutMs(request.readTimeoutMs());

        if (config.isDefaultConfig()) {
            clearOtherDefaults(tenantId, null);
        }
        var saved = repository.save(config);
        log.info("Created voice provider config {} ({}) for tenant {}", saved.getId(), saved.getProviderType(), tenantId);
        return toResponse(saved);
    }

    @Transactional
    public VoiceProviderConfigResponse updateConfig(UUID tenantId, UUID configId, UpdateVoiceProviderConfigRequest request) {
        var config = findOrThrow(tenantId, configId);
        if (request.name() != null) {
            var name = request.name().trim();
            if (repository.existsByTenantIdAndNameIgnoreCaseAndIdNot(tenantId, name, configId)) {
                throw new IllegalStateException("A provider configuration named '" + name + "' already exists");
            }
            config.setName(name);
        }
        if (request.telephonyProvider() != null) config.setTelephonyProvider(request.telephonyProvider());
        if (request.baseUrl() != null) config.setBaseUrl(request.baseUrl());
        if (request.credentialRef() != null) config.setCredentialRef(validReference(request.credentialRef()));
        if (request.webhookSecretRef() != null) config.setWebhookSecretRef(validReference(request.webhookSecretRef()));
        if (request.providerAgentId() != null) config.setProviderAgentId(request.providerAgentId());
        if (request.fromNumber() != null) config.setFromNumber(request.fromNumber());
        if (request.callerNumberPurpose() != null) config.setCallerNumberPurpose(request.callerNumberPurpose());
        if (request.settings() != null) config.setSettingsJson(writeSettings(request.settings()));
        if (request.enabled() != null) config.setEnabled(request.enabled());
        if (request.maxConcurrentCalls() != null) config.setMaxConcurrentCalls(request.maxConcurrentCalls());
        if (request.requestsPerSecond() != null) config.setRequestsPerSecond(request.requestsPerSecond());
        if (request.connectTimeoutMs() != null) config.setConnectTimeoutMs(request.connectTimeoutMs());
        if (request.readTimeoutMs() != null) config.setReadTimeoutMs(request.readTimeoutMs());
        if (request.defaultConfig() != null) {
            if (request.defaultConfig()) {
                clearOtherDefaults(tenantId, configId);
            }
            config.setDefaultConfig(request.defaultConfig());
        }
        log.info("Updated voice provider config {} for tenant {}", configId, tenantId);
        return toResponse(repository.save(config));
    }

    @Transactional
    public void deleteConfig(UUID tenantId, UUID configId) {
        var config = findOrThrow(tenantId, configId);
        repository.delete(config);
        log.info("Deleted voice provider config {} for tenant {}", configId, tenantId);
    }

    /** Checks, without calling the provider, whether this configuration could place calls now. */
    public ProviderReadinessResponse checkReadiness(UUID tenantId, UUID configId) {
        var config = findOrThrow(tenantId, configId);
        var issues = new ArrayList<String>();
        var capabilities = registry.find(config.getProviderType()).map(a -> a.capabilities()).orElse(null);
        if (capabilities == null) {
            issues.add("No adapter is installed for " + config.getProviderType());
            return new ProviderReadinessResponse(configId, config.getProviderType(), IntegrationStatus.PENDING, false, issues);
        }
        issues.addAll(usagePolicy.blockingReasons(capabilities));
        if (!config.isEnabled()) {
            issues.add("Configuration is disabled");
        }
        if (config.getProviderType() != ProviderType.MOCK) {
            if (config.getCredentialRef() == null) {
                issues.add("No API key reference set");
            } else if (credentialResolver.resolve(config.getCredentialRef()).isEmpty()) {
                issues.add("Environment variable " + config.getCredentialRef() + " is not set on the server");
            }
            if (config.getProviderAgentId() == null || config.getProviderAgentId().isBlank()) {
                issues.add("No provider agent id set (the agent created in the provider's dashboard)");
            }
            if (config.getFromNumber() == null) {
                issues.add("No caller number set");
            }
            if (config.getCallerNumberPurpose() == null) {
                issues.add("Caller number purpose (promotional 140-series or service 1600-series) is not set");
            }
        }
        if (capabilities.signedWebhooks()) {
            if (config.getWebhookSecretRef() == null) {
                issues.add("No webhook secret reference set");
            } else if (credentialResolver.resolve(config.getWebhookSecretRef()).isEmpty()) {
                issues.add("Environment variable " + config.getWebhookSecretRef() + " is not set on the server");
            }
        }
        log.info("Readiness check for voice provider config {}: {} issue(s)", configId, issues.size());
        return new ProviderReadinessResponse(configId, config.getProviderType(), capabilities.status(), issues.isEmpty(), issues);
    }

    /** Builds the adapter context with secrets resolved from the environment. Never log the result's secrets. */
    public ProviderContext resolveContext(UUID tenantId, UUID configId) {
        var config = findOrThrow(tenantId, configId);
        return new ProviderContext(tenantId, configId, config.getBaseUrl(),
                config.getCredentialRef() == null ? null : credentialResolver.resolve(config.getCredentialRef()).orElse(null),
                config.getWebhookSecretRef() == null ? null : credentialResolver.resolve(config.getWebhookSecretRef()).orElse(null),
                config.getProviderAgentId(), config.getFromNumber(), readSettings(config.getSettingsJson()),
                Duration.ofMillis(config.getConnectTimeoutMs()), Duration.ofMillis(config.getReadTimeoutMs()));
    }

    private VoiceProviderConfig findOrThrow(UUID tenantId, UUID configId) {
        return repository.findByIdAndTenantId(configId, tenantId)
                .orElseThrow(() -> new VoiceResourceNotFoundException("Voice provider configuration", configId));
    }

    private void clearOtherDefaults(UUID tenantId, UUID keepId) {
        repository.findAllByTenantIdAndDefaultConfigTrue(tenantId).stream()
                .filter(c -> !c.getId().equals(keepId))
                .forEach(c -> {
                    c.setDefaultConfig(false);
                    repository.save(c);
                });
    }

    private String validReference(String reference) {
        if (reference == null || reference.isBlank()) {
            return null;
        }
        if (!credentialResolver.isValidReference(reference)) {
            throw new IllegalArgumentException("Credential reference must be an environment variable name starting with VOICE_");
        }
        return reference;
    }

    private String writeSettings(Map<String, String> settings) {
        if (settings == null || settings.isEmpty()) {
            return null;
        }
        settings.keySet().forEach(key -> {
            if (key == null || key.isBlank()) {
                throw new IllegalArgumentException("Setting names must not be blank");
            }
            if (SECRET_LIKE_KEY.matcher(key.toLowerCase(Locale.ROOT)).matches()) {
                throw new IllegalArgumentException("Setting '" + key + "' looks like a secret; use a VOICE_ credential reference instead");
            }
        });
        try {
            return objectMapper.writeValueAsString(new TreeMap<>(settings));
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Settings could not be stored");
        }
    }

    private Map<String, String> readSettings(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(json, SETTINGS_TYPE);
        } catch (JsonProcessingException e) {
            log.warn("Stored voice provider settings are not valid JSON; ignoring them");
            return Map.of();
        }
    }

    private VoiceProviderConfigResponse toResponse(VoiceProviderConfig config) {
        var status = registry.find(config.getProviderType())
                .map(a -> a.capabilities())
                .map(ProviderCapabilities::status)
                .orElse(IntegrationStatus.PENDING);
        return VoiceProviderConfigResponse.from(config, status, readSettings(config.getSettingsJson()),
                isSet(config.getCredentialRef()), isSet(config.getWebhookSecretRef()),
                webhookUrls.forConfig(config.getProviderType(), config.getTenantId(), config.getId()));
    }

    private boolean isSet(String reference) {
        return reference != null && credentialResolver.resolve(reference).isPresent();
    }
}
