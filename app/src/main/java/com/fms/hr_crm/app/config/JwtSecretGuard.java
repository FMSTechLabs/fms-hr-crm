package com.fms.hr_crm.app.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import java.util.Base64;

/**
 * Stops the app from starting in preprod or prod with a missing, weak or built-in JWT key.
 * <p>
 * {@code application.yaml} keeps a development key so h2, local and tests run with no setup. That key is
 * public (it is in the repository), so anyone could sign their own tokens with it. In a real environment
 * {@code JWT_SECRET} must be set to a private Base64 key of at least 256 bits.
 */
@Component
@Slf4j
public class JwtSecretGuard implements InitializingBean {

    /** The development key from application.yaml. */
    static final String DEVELOPMENT_KEY =
            "dGhpcy1pcy1hLXZlcnktc2VjdXJlLXNlY3JldC1rZXktZm9yLWhyLWNybS1zeXN0ZW0tMjAyNg==";
    static final int MIN_KEY_BYTES = 32;

    private final Environment environment;

    public JwtSecretGuard(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void afterPropertiesSet() {
        if (!environment.acceptsProfiles(Profiles.of("preprod", "prod"))) {
            return;
        }
        check(environment.getProperty("jwt.secret"));
        log.info("JWT key check passed");
    }

    static void check(String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("JWT_SECRET is not set. Generate one with: openssl rand -base64 32");
        }
        if (DEVELOPMENT_KEY.equals(secret.trim())) {
            throw new IllegalStateException(
                    "JWT_SECRET is the public development key. Set a private key: openssl rand -base64 32");
        }
        byte[] key;
        try {
            key = Base64.getDecoder().decode(secret.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("JWT_SECRET must be Base64 encoded", e);
        }
        if (key.length < MIN_KEY_BYTES) {
            throw new IllegalStateException("JWT_SECRET must be at least 256 bits (32 bytes) once decoded");
        }
    }
}
