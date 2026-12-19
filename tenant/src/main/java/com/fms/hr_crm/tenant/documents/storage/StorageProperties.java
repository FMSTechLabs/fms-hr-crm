package com.fms.hr_crm.tenant.documents.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

import java.time.Duration;

/**
 * Document storage ({@code app.storage}). The Supabase service key is a secret and comes from the environment
 * ({@code SUPABASE_SERVICE_KEY}); it is only ever used by the backend.
 *
 * @param provider    "local" (files on this server, for development) or "supabase"
 * @param maxFileSize largest single upload
 * @param linkTtl     how long a download link works
 */
@ConfigurationProperties("app.storage")
public record StorageProperties(String provider, DataSize maxFileSize, Duration linkTtl, Local local, Supabase supabase) {

    public StorageProperties {
        provider = provider == null || provider.isBlank() ? "local" : provider.strip().toLowerCase();
        maxFileSize = maxFileSize == null ? DataSize.ofMegabytes(10) : maxFileSize;
        linkTtl = linkTtl == null ? Duration.ofMinutes(5) : linkTtl;
        local = local == null ? new Local(null) : local;
        supabase = supabase == null ? new Supabase(null, null, null) : supabase;
    }

    /** @param root folder the files go in */
    public record Local(String root) {
        public Local {
            root = root == null || root.isBlank() ? "./data/documents" : root;
        }
    }

    /**
     * @param url        the project URL, e.g. https://abcd.supabase.co
     * @param bucket     a private bucket, one per environment
     * @param serviceKey from SUPABASE_SERVICE_KEY; never logged
     */
    public record Supabase(String url, String bucket, String serviceKey) {
        @Override
        public String toString() {
            return "Supabase[url=" + url + ", bucket=" + bucket + ", serviceKey=" + (serviceKey == null || serviceKey.isBlank() ? "unset" : "set") + "]";
        }
    }
}
