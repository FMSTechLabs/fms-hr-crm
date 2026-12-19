package com.fms.hr_crm.tenant.documents.storage;

import java.time.Duration;
import java.util.Optional;

/**
 * Where document bytes are kept. Keys always start with the tenant id; implementations must not let a key leave
 * its tenant's space (no "..", no absolute paths).
 */
public interface DocumentStorage {

    void put(String key, byte[] content, String contentType);

    byte[] get(String key);

    void delete(String key);

    /** A link that downloads the file for a short time without signing in, when the provider supports one. */
    Optional<String> signedUrl(String key, Duration validFor);

    /** For logs and the status page, e.g. "local" or "supabase". */
    String name();
}
