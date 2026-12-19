package com.fms.hr_crm.tenant.documents.storage;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.nio.file.Path;

/** Chooses where documents are kept from {@code app.storage.provider}. */
@Configuration
@EnableConfigurationProperties(StorageProperties.class)
public class StorageConfig {

    @Bean
    public DocumentStorage documentStorage(StorageProperties properties, SupabaseStorageClient supabase) {
        return switch (properties.provider()) {
            case "local" -> new LocalDocumentStorage(Path.of(properties.local().root()));
            case "supabase" -> new SupabaseDocumentStorage(supabase, properties.supabase());
            default -> throw new IllegalStateException("Unknown app.storage.provider '" + properties.provider() + "'");
        };
    }
}
