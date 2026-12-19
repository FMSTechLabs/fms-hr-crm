package com.fms.hr_crm.ai.client;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.errors.AnthropicException;
import com.anthropic.models.beta.AnthropicBeta;
import com.anthropic.models.beta.messages.BetaOutputConfig;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.beta.messages.MessageCreateParams;
import com.anthropic.models.beta.messages.StructuredContentBlock;
import com.fms.hr_crm.ai.audit.AiAuditService;
import com.fms.hr_crm.ai.config.AiProperties;
import com.fms.hr_crm.common.api.ai.AiUnavailableException;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * The only class that calls the Claude API (official Anthropic Java SDK). One request, one structured (JSON schema)
 * answer. Blocking and slow: callers run it off the request thread. Every call is audited.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ClaudeApiClient {

    private final AiProperties properties;
    private final AiAuditService audit;
    private volatile AnthropicClient client;

    public boolean available() {
        return properties.isConfigured();
    }

    /**
     * Asks Claude and returns the answer parsed as {@code type}, whose JSON schema the API enforces.
     *
     * @throws AiUnavailableException when AI is off, the call fails, Claude declines, or the answer is cut off
     */
    public <T> T structured(String feature, UUID tenantId, String system, String user, Class<T> type) {
        if (!available()) {
            throw new AiUnavailableException("AI is not switched on");
        }
        var builder = MessageCreateParams.builder()
                .model(properties.getModel())
                .maxTokens(properties.getMaxTokens())
                .system(system)
                .addUserMessage(user)
                .outputConfig(type, BetaOutputConfig.Effort.of(properties.getEffort()));
        if (properties.isFallbacks()) {
            builder.fallbacksDefault().addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01);
        }
        long started = System.currentTimeMillis();
        try {
            var message = client().beta().messages().create(builder.build());
            var stop = message.stopReason().map(Object::toString).orElse("unknown");
            audit.log(new AiAuditService.AiCall(feature, tenantId, properties.getModel(), message.usage().inputTokens(),
                    message.usage().outputTokens(), stop, System.currentTimeMillis() - started, null));
            if (message.stopReason().filter(BetaStopReason.REFUSAL::equals).isPresent()) {
                throw new AiUnavailableException("The AI declined to answer");
            }
            if (message.stopReason().filter(BetaStopReason.MAX_TOKENS::equals).isPresent()) {
                throw new AiUnavailableException("The AI answer was cut off");
            }
            return message.content().stream()
                    .flatMap(block -> block.text().stream())
                    .findFirst()
                    .map(text -> text.text())
                    .orElseThrow(() -> new AiUnavailableException("The AI gave no answer"));
        } catch (AnthropicException | IllegalStateException | IllegalArgumentException e) {
            audit.log(new AiAuditService.AiCall(feature, tenantId, properties.getModel(), 0, 0, null,
                    System.currentTimeMillis() - started, e.getClass().getSimpleName() + ": " + e.getMessage()));
            throw new AiUnavailableException("The AI call failed", e);
        }
    }

    private AnthropicClient client() {
        var current = client;
        if (current == null) {
            synchronized (this) {
                if (client == null) {
                    var builder = AnthropicOkHttpClient.builder().apiKey(properties.getApiKey()).timeout(properties.getTimeout());
                    if (properties.getBaseUrl() != null && !properties.getBaseUrl().isBlank()) {
                        builder.baseUrl(properties.getBaseUrl());
                    }
                    client = builder.build();
                    log.info("Claude client ready ({})", properties);
                }
                current = client;
            }
        }
        return current;
    }

    @PreDestroy
    void close() {
        if (client != null) {
            client.close();
        }
    }
}
