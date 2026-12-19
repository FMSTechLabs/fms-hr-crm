package com.fms.hr_crm.tenant.documents.storage;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class SupabaseDocumentStorageTest {

    private final SupabaseStorageClient client = mock(SupabaseStorageClient.class);
    private final SupabaseDocumentStorage storage = new SupabaseDocumentStorage(client,
            new StorageProperties.Supabase("https://abcd.supabase.co/", "docs-preprod", "service-key"));

    @Test
    void callsThePrivateBucketWithTheServiceKey() {
        storage.put("t/lead/r/d-a.pdf", new byte[] {1}, "application/pdf");
        verify(client).upload("Bearer service-key", "service-key", "application/pdf", "false", "docs-preprod",
                "t/lead/r/d-a.pdf", new byte[] {1});
        when(client.download("Bearer service-key", "service-key", "docs-preprod", "t/lead/r/d-a.pdf")).thenReturn(new byte[] {7});
        assertThat(storage.get("t/lead/r/d-a.pdf")).containsExactly(7);
        storage.delete("t/lead/r/d-a.pdf");
        verify(client).delete("Bearer service-key", "service-key", "docs-preprod", "t/lead/r/d-a.pdf");
        assertThat(storage.name()).isEqualTo("supabase");
    }

    @Test
    void signedLinksBecomeFullUrls() {
        when(client.sign(anyString(), anyString(), anyString(), anyString(), any()))
                .thenReturn(Map.of("signedURL", "/object/sign/docs-preprod/t/a.pdf?token=x"));
        assertThat(storage.signedUrl("t/a.pdf", Duration.ofMinutes(5)))
                .contains("https://abcd.supabase.co/storage/v1/object/sign/docs-preprod/t/a.pdf?token=x");
        verify(client).sign("Bearer service-key", "service-key", "docs-preprod", "t/a.pdf", Map.of("expiresIn", 300L));

        when(client.sign(anyString(), anyString(), anyString(), anyString(), any()))
                .thenReturn(Map.of("signedURL", "https://cdn.example/x"));
        assertThat(storage.signedUrl("t/a.pdf", Duration.ofMinutes(5))).contains("https://cdn.example/x");

        when(client.sign(anyString(), anyString(), anyString(), anyString(), any())).thenReturn(Map.of());
        assertThatThrownBy(() -> storage.signedUrl("t/a.pdf", Duration.ofMinutes(5))).isInstanceOf(StorageException.class);
    }

    @Test
    void providerFailuresBecomeStorageErrorsWithoutDetails() {
        doThrow(new RuntimeException("401 Bearer service-key rejected")).when(client)
                .delete(anyString(), anyString(), anyString(), anyString());
        assertThatThrownBy(() -> storage.delete("t/a.pdf"))
                .isInstanceOf(StorageException.class)
                .hasMessageNotContaining("service-key");
        assertThatThrownBy(() -> storage.get("../a")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void missingConfigurationStopsStartup() {
        assertThatThrownBy(() -> new SupabaseDocumentStorage(client, new StorageProperties.Supabase("https://x", "b", " ")))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("SUPABASE_SERVICE_KEY");
        assertThat(new StorageProperties.Supabase("u", "b", "secret").toString()).doesNotContain("secret");
        var defaults = new StorageProperties(null, null, null, null, null);
        assertThat(defaults.provider()).isEqualTo("local");
        assertThat(defaults.local().root()).isEqualTo("./data/documents");
    }
}
