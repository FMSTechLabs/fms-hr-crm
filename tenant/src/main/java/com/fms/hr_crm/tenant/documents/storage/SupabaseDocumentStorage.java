package com.fms.hr_crm.tenant.documents.storage;

import lombok.extern.slf4j.Slf4j;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

/**
 * Keeps files in a private Supabase Storage bucket. The service key stays on the backend; people download through
 * short-lived signed links.
 */
@Slf4j
public class SupabaseDocumentStorage implements DocumentStorage {

    private final SupabaseStorageClient client;
    private final String baseUrl;
    private final String bucket;
    private final String serviceKey;

    public SupabaseDocumentStorage(SupabaseStorageClient client, StorageProperties.Supabase config) {
        if (blank(config.url()) || blank(config.bucket()) || blank(config.serviceKey())) {
            throw new IllegalStateException("Supabase storage needs app.storage.supabase.url, .bucket and SUPABASE_SERVICE_KEY");
        }
        this.client = client;
        this.baseUrl = config.url().replaceAll("/+$", "");
        this.bucket = config.bucket();
        this.serviceKey = config.serviceKey();
        log.info("Documents are stored in Supabase bucket {} at {}", bucket, baseUrl);
    }

    @Override
    public void put(String key, byte[] content, String contentType) {
        call("store", key, () -> {
            client.upload(bearer(), serviceKey, contentType, "false", bucket, StorageKeys.check(key), content);
            return null;
        });
    }

    @Override
    public byte[] get(String key) {
        return call("read", key, () -> client.download(bearer(), serviceKey, bucket, StorageKeys.check(key)));
    }

    @Override
    public void delete(String key) {
        call("delete", key, () -> {
            client.delete(bearer(), serviceKey, bucket, StorageKeys.check(key));
            return null;
        });
    }

    @Override
    public Optional<String> signedUrl(String key, Duration validFor) {
        Map<String, Object> answer = call("sign", key, () -> client.sign(bearer(), serviceKey, bucket, StorageKeys.check(key),
                Map.of("expiresIn", Math.max(1, validFor.toSeconds()))));
        var url = answer == null ? null : answer.get("signedURL");
        if (url == null) {
            throw new StorageException("Supabase returned no signed link for " + key);
        }
        var text = url.toString();
        return Optional.of(text.startsWith("http") ? text : baseUrl + "/storage/v1" + (text.startsWith("/") ? "" : "/") + text);
    }

    @Override
    public String name() {
        return "supabase";
    }

    private String bearer() {
        return "Bearer " + serviceKey;
    }

    private <T> T call(String what, String key, java.util.function.Supplier<T> work) {
        try {
            return work.get();
        } catch (StorageException | IllegalArgumentException e) {
            throw e;
        } catch (RuntimeException e) {
            // the Feign message can carry the request; log only the kind of failure
            throw new StorageException("Supabase could not " + what + " " + key + ": " + e.getClass().getSimpleName());
        }
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
