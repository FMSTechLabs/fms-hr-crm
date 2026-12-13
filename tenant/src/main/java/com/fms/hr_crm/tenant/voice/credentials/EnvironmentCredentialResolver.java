package com.fms.hr_crm.tenant.voice.credentials;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Reads provider secrets from environment variables / Spring properties.
 * Only names starting with {@code VOICE_} are allowed, so a tenant admin cannot point a provider
 * configuration at unrelated secrets such as JWT_SECRET or DB_PASS.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class EnvironmentCredentialResolver implements CredentialResolver {

    public static final String REFERENCE_REGEX = "^VOICE_[A-Z0-9_]{1,100}$";
    private static final Pattern REFERENCE = Pattern.compile(REFERENCE_REGEX);

    private final Environment environment;

    @Override
    public boolean isValidReference(String reference) {
        return reference != null && REFERENCE.matcher(reference).matches();
    }

    @Override
    public Optional<String> resolve(String reference) {
        if (!isValidReference(reference)) {
            log.debug("Rejected credential reference with invalid shape");
            return Optional.empty();
        }
        var value = environment.getProperty(reference);
        return value == null || value.isBlank() ? Optional.empty() : Optional.of(value);
    }
}
