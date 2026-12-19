package com.fms.hr_crm.tenant.documents.storage;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

import java.util.Map;

/**
 * Supabase Storage REST API (private buckets). Every call carries the service key as a bearer token; keys may contain
 * slashes, which are kept as path separators.
 */
@FeignClient(name = "supabase-storage", url = "${app.storage.supabase.url:http://localhost:54321}")
public interface SupabaseStorageClient {

    @PostMapping("/storage/v1/object/{bucket}/{key}")
    void upload(@RequestHeader("Authorization") String authorization,
                @RequestHeader("apikey") String apiKey,
                @RequestHeader("Content-Type") String contentType,
                @RequestHeader("x-upsert") String upsert,
                @PathVariable("bucket") String bucket,
                @PathVariable("key") String key,
                @RequestBody byte[] content);

    @GetMapping("/storage/v1/object/{bucket}/{key}")
    byte[] download(@RequestHeader("Authorization") String authorization,
                    @RequestHeader("apikey") String apiKey,
                    @PathVariable("bucket") String bucket,
                    @PathVariable("key") String key);

    @DeleteMapping("/storage/v1/object/{bucket}/{key}")
    void delete(@RequestHeader("Authorization") String authorization,
                @RequestHeader("apikey") String apiKey,
                @PathVariable("bucket") String bucket,
                @PathVariable("key") String key);

    /** Returns {"signedURL": "/object/sign/...?token=..."} (relative to /storage/v1) or a full URL. */
    @PostMapping(value = "/storage/v1/object/sign/{bucket}/{key}", consumes = "application/json")
    Map<String, Object> sign(@RequestHeader("Authorization") String authorization,
                             @RequestHeader("apikey") String apiKey,
                             @PathVariable("bucket") String bucket,
                             @PathVariable("key") String key,
                             @RequestBody Map<String, Object> body);
}
