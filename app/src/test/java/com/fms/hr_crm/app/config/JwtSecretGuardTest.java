package com.fms.hr_crm.app.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtSecretGuardTest {

    private static final String STRONG = Base64.getEncoder().encodeToString(new byte[32]);

    private static JwtSecretGuard guard(String profile, String secret) {
        var env = new MockEnvironment();
        env.setActiveProfiles(profile);
        if (secret != null) env.setProperty("jwt.secret", secret);
        return new JwtSecretGuard(env);
    }

    @Test
    void prodRefusesTheDevelopmentKey() {
        assertThatThrownBy(() -> guard("prod", JwtSecretGuard.DEVELOPMENT_KEY).afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("development key");
    }

    @Test
    void preprodRefusesAMissingKey() {
        assertThatThrownBy(() -> guard("preprod", null).afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("not set");
    }

    @Test
    void prodRefusesAShortKey() {
        var shortKey = Base64.getEncoder().encodeToString(new byte[16]);
        assertThatThrownBy(() -> guard("prod", shortKey).afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("256 bits");
    }

    @Test
    void prodRefusesANonBase64Key() {
        assertThatThrownBy(() -> guard("prod", "not base64 !!!").afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("Base64");
    }

    @Test
    void prodAcceptsAStrongKey() {
        assertThatCode(() -> guard("prod", STRONG).afterPropertiesSet()).doesNotThrowAnyException();
    }

    @Test
    void developmentProfilesKeepTheBuiltInKey() {
        assertThatCode(() -> guard("h2", JwtSecretGuard.DEVELOPMENT_KEY).afterPropertiesSet()).doesNotThrowAnyException();
        assertThatCode(() -> guard("local", JwtSecretGuard.DEVELOPMENT_KEY).afterPropertiesSet()).doesNotThrowAnyException();
    }
}
