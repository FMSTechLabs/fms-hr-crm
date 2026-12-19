package com.fms.hr_crm.tenant.documents.storage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LocalDocumentStorageTest {

    @TempDir
    Path root;

    @Test
    void storesReadsAndDeletesUnderTheRoot() throws Exception {
        var storage = new LocalDocumentStorage(root);
        storage.put("t1/lead/r1/d1-a.pdf", new byte[] {1, 2, 3}, "application/pdf");
        assertThat(Files.exists(root.resolve("t1/lead/r1/d1-a.pdf"))).isTrue();
        assertThat(storage.get("t1/lead/r1/d1-a.pdf")).containsExactly(1, 2, 3);
        assertThat(storage.signedUrl("t1/lead/r1/d1-a.pdf", Duration.ofMinutes(1))).isEmpty();
        assertThat(storage.name()).isEqualTo("local");
        storage.delete("t1/lead/r1/d1-a.pdf");
        storage.delete("t1/lead/r1/d1-a.pdf"); // already gone is fine
        assertThatThrownBy(() -> storage.get("t1/lead/r1/d1-a.pdf")).isInstanceOf(StorageException.class);
    }

    @Test
    void keysCannotLeaveTheirSpace() {
        var storage = new LocalDocumentStorage(root);
        for (var key : new String[] {"../x", "/etc/passwd", "a/../../b", "a//b", "a/b c", "", "a/./b"}) {
            assertThatThrownBy(() -> storage.put(key, new byte[] {1}, "text/plain"))
                    .as(key).isInstanceOf(IllegalArgumentException.class);
        }
    }
}
