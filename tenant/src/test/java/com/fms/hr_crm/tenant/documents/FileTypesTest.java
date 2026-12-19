package com.fms.hr_crm.tenant.documents;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class FileTypesTest {

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.ISO_8859_1);
    }

    @Test
    void allowedFilesAreRecognisedByNameAndContent() {
        assertThat(FileTypes.detect("Offer.PDF", bytes("%PDF-1.7 ..."))).contains("application/pdf");
        assertThat(FileTypes.detect("a.png", new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0})).contains("image/png");
        assertThat(FileTypes.detect("a.jpeg", new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0})).contains("image/jpeg");
        assertThat(FileTypes.detect("a.webp", bytes("RIFF\0\0\0\0WEBPVP8 "))).contains("image/webp");
        assertThat(FileTypes.detect("deed.docx", bytes("PK\u0003\u0004rest"))).isPresent();
        assertThat(FileTypes.detect("notes.txt", bytes("hello"))).contains("text/plain");
    }

    @Test
    void renamedOrUnknownFilesAreRefused() {
        assertThat(FileTypes.detect("invoice.pdf", bytes("MZ\u0090\0 windows program"))).isEmpty();
        assertThat(FileTypes.detect("run.exe", bytes("MZ"))).isEmpty();
        assertThat(FileTypes.detect("page.html", bytes("<html>"))).isEmpty();
        assertThat(FileTypes.detect("noext", bytes("%PDF-"))).isEmpty();
        assertThat(FileTypes.detect("bin.txt", new byte[] {'a', 0, 'b'})).isEmpty();
        assertThat(FileTypes.detect("a.pdf", new byte[0])).isEmpty();
    }

    @Test
    void namesAreCleaned() {
        assertThat(FileTypes.cleanName("C:\\Users\\me\\Sale deed \"final\".pdf")).isEqualTo("Sale deed final.pdf");
        assertThat(FileTypes.cleanName("../../etc/passwd")).isEqualTo("passwd");
        assertThat(FileTypes.cleanName("  ")).isEqualTo("file");
        assertThat(FileTypes.keyName("Sale deed (v2).pdf")).isEqualTo("Sale_deed__v2_.pdf");
        assertThat(FileTypes.keyName("..hidden")).isEqualTo("_hidden");
        assertThat(FileTypes.cleanName("x".repeat(200) + ".pdf")).hasSize(150).endsWith(".pdf");
    }
}
