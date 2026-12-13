package com.fms.hr_crm.tenant.voice.credentials;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;

class EnvironmentCredentialResolverTest {

    private final MockEnvironment env = new MockEnvironment()
            .withProperty("VOICE_BOLNA_API_KEY", "abc")
            .withProperty("VOICE_EMPTY", " ")
            .withProperty("JWT_SECRET", "must-not-leak");
    private final EnvironmentCredentialResolver resolver = new EnvironmentCredentialResolver(env);

    @Test
    void resolvesVoicePrefixedVariables() {
        assertThat(resolver.resolve("VOICE_BOLNA_API_KEY")).contains("abc");
    }

    @Test
    void refusesReferencesOutsideTheVoiceNamespace() {
        assertThat(resolver.isValidReference("JWT_SECRET")).isFalse();
        assertThat(resolver.resolve("JWT_SECRET")).isEmpty();
        assertThat(resolver.isValidReference("voice_lowercase")).isFalse();
        assertThat(resolver.isValidReference(null)).isFalse();
    }

    @Test
    void missingOrBlankValuesResolveToEmpty() {
        assertThat(resolver.resolve("VOICE_NOT_SET")).isEmpty();
        assertThat(resolver.resolve("VOICE_EMPTY")).isEmpty();
    }
}
