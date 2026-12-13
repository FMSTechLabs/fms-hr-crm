package com.fms.hr_crm.tenant.voice.credentials;

import java.util.Optional;

/**
 * Resolves a credential reference (the NAME of a secret, as stored in the database) to its value.
 * The database never holds the secret itself.
 */
public interface CredentialResolver {

    /** True if the reference has an allowed shape (e.g. VOICE_BOLNA_API_KEY). */
    boolean isValidReference(String reference);

    /** The secret value, or empty if the reference is invalid or not set. */
    Optional<String> resolve(String reference);
}
