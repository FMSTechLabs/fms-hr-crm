package com.fms.hr_crm.tenant.voice.provider.bolna;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.fms.hr_crm.tenant.voice.provider.ProviderErrorKind;
import com.fms.hr_crm.tenant.voice.provider.ProviderException;
import com.fms.hr_crm.tenant.voice.provider.model.NormalizedCallStatus;
import com.fms.hr_crm.tenant.voice.provider.model.OutboundCallRequest;
import com.fms.hr_crm.tenant.voice.provider.model.ProviderContext;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Runs the real Feign client against WireMock standing in for api.bolna.ai. No real calls are made. */
@SpringBootTest
@ActiveProfiles("test")
class BolnaVoiceProviderAdapterTest {

    private static WireMockServer bolna;

    @Autowired
    private BolnaVoiceProviderAdapter adapter;

    @BeforeAll
    static void startServer() {
        bolna = new WireMockServer(wireMockConfig().dynamicPort());
        bolna.start();
    }

    @AfterAll
    static void stopServer() {
        bolna.stop();
    }

    @BeforeEach
    void reset() {
        bolna.resetAll();
    }

    private ProviderContext context(String secret, Map<String, String> settings, Duration readTimeout) {
        return new ProviderContext(UUID.randomUUID(), UUID.randomUUID(), bolna.baseUrl(), "bn-test-key", secret,
                "agent-123", "+918000000000", settings, Duration.ofSeconds(1), readTimeout);
    }

    private ProviderContext context() {
        return context(null, Map.of(), Duration.ofSeconds(2));
    }

    private static OutboundCallRequest request() {
        return new OutboundCallRequest("crm-call-1", "crm-call-1", "+919876543210", null, Map.of("lead_first_name", "Priya"), null);
    }

    @Test
    void placesCallWithDocumentedBody() {
        bolna.stubFor(post("/call").willReturn(okJson("{\"message\":\"done\",\"status\":\"queued\",\"execution_id\":\"exec-42\"}")));

        var result = adapter.initiateCall(context(), request());

        assertThat(result.providerCallId()).isEqualTo("exec-42");
        assertThat(result.status()).isEqualTo(NormalizedCallStatus.QUEUED);
        bolna.verify(postRequestedFor(urlEqualTo("/call"))
                .withHeader("Authorization", equalTo("Bearer bn-test-key"))
                .withRequestBody(matchingJsonPath("$.agent_id", equalTo("agent-123")))
                .withRequestBody(matchingJsonPath("$.recipient_phone_number", equalTo("+919876543210")))
                .withRequestBody(matchingJsonPath("$.from_phone_number", equalTo("+918000000000")))
                .withRequestBody(matchingJsonPath("$.user_data.lead_first_name", equalTo("Priya")))
                .withRequestBody(notContaining("retry_config")));
    }

    @Test
    void mapsHttpErrors() {
        bolna.stubFor(post("/call").willReturn(aResponse().withStatus(401).withBody("{\"message\":\"bad key\"}")));
        assertKind(() -> adapter.initiateCall(context(), request()), ProviderErrorKind.AUTHENTICATION);

        bolna.stubFor(post("/call").willReturn(aResponse().withStatus(429).withBody("{\"retry_after_seconds\":30}")));
        assertKind(() -> adapter.initiateCall(context(), request()), ProviderErrorKind.RATE_LIMITED);

        bolna.stubFor(post("/call").willReturn(aResponse().withStatus(400)
                .withBody("{\"error\":400,\"message\":\"Invalid number +919876543210\"}")));
        assertThatThrownBy(() -> adapter.initiateCall(context(), request()))
                .isInstanceOfSatisfying(ProviderException.class, e -> {
                    assertThat(e.getKind()).isEqualTo(ProviderErrorKind.BAD_REQUEST);
                    assertThat(e.getMessage()).doesNotContain("9876543210");
                });

        bolna.stubFor(post("/call").willReturn(aResponse().withStatus(503)));
        assertKind(() -> adapter.initiateCall(context(), request()), ProviderErrorKind.UNAVAILABLE);
    }

    @Test
    void readTimeoutOnCallIsUncertainAndNotRetryable() {
        bolna.stubFor(post("/call").willReturn(okJson("{\"execution_id\":\"late\"}").withFixedDelay(1500)));
        assertThatThrownBy(() -> adapter.initiateCall(context(null, Map.of(), Duration.ofMillis(300)), request()))
                .isInstanceOfSatisfying(ProviderException.class, e -> {
                    assertThat(e.getKind()).isEqualTo(ProviderErrorKind.TIMEOUT_UNCERTAIN);
                    assertThat(e.isRetryable()).isFalse();
                });
    }

    @Test
    void readsExecutionAndStopsCall() {
        bolna.stubFor(get("/executions/exec-42").willReturn(okJson("""
                {"id":"exec-42","status":"completed","conversation_duration":40,"transcript":"assistant: Hi\\nuser: Hello",
                 "created_at":"2026-12-12T10:00:00Z","updated_at":"2026-12-12T10:00:50Z",
                 "telephony_data":{"recording_url":"https://rec.example/42.mp3"}}
                """)));
        bolna.stubFor(post("/call/exec-42/stop").willReturn(okJson("{\"message\":\"done\",\"status\":\"stopped\",\"execution_id\":\"exec-42\"}")));

        var snapshot = adapter.getCall(context(), "exec-42");
        adapter.terminateCall(context(), "exec-42");

        assertThat(snapshot.status()).isEqualTo(NormalizedCallStatus.COMPLETED);
        assertThat(snapshot.transcript()).hasSize(2);
        bolna.verify(postRequestedFor(urlEqualTo("/call/exec-42/stop")).withHeader("Authorization", equalTo("Bearer bn-test-key")));
    }

    @Test
    void missingApiKeyFailsWithoutContactingBolna() {
        var noKey = new ProviderContext(UUID.randomUUID(), UUID.randomUUID(), bolna.baseUrl(), null, null,
                "agent-123", null, Map.of(), Duration.ofSeconds(1), Duration.ofSeconds(1));
        assertKind(() -> adapter.initiateCall(noKey, request()), ProviderErrorKind.AUTHENTICATION);
        assertThat(bolna.getAllServeEvents()).isEmpty();
    }

    @Test
    void verifiesOptionalTokenAndTranslatesWebhook() {
        var body = "{\"id\":\"exec-42\",\"status\":\"ringing\",\"updated_at\":\"2026-12-12T10:00:03Z\"}";
        assertThat(adapter.verifyWebhook(context(), body, Map.of()).valid()).isTrue();

        var withSecret = context("shared-token", Map.of(), Duration.ofSeconds(1));
        assertThat(adapter.verifyWebhook(withSecret, body, Map.of()).valid()).isFalse();
        assertThat(adapter.verifyWebhook(withSecret, body, Map.of("x-webhook-token", "wrong")).valid()).isFalse();
        assertThat(adapter.verifyWebhook(withSecret, body, Map.of("x-webhook-token", "shared-token")).valid()).isTrue();

        var events = adapter.translateWebhook(context(), body, Map.of());
        assertThat(events).singleElement().satisfies(e -> {
            assertThat(e.providerCallId()).isEqualTo("exec-42");
            assertThat(e.dedupKey()).isEqualTo("bolna:exec-42:ringing:2026-12-12T10:00:03Z");
            assertThat(e.snapshot().status()).isEqualTo(NormalizedCallStatus.RINGING);
        });
        assertKind(() -> adapter.translateWebhook(context(), "not json", Map.of()), ProviderErrorKind.BAD_REQUEST);
    }

    private static void assertKind(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, ProviderErrorKind kind) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ProviderException.class, e -> assertThat(e.getKind()).isEqualTo(kind));
    }
}
