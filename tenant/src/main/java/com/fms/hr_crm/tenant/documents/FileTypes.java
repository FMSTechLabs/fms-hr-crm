package com.fms.hr_crm.tenant.documents;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * The kinds of file that may be attached, by extension, each checked against the file's first bytes so a renamed
 * program is refused. The stored content type comes from here, never from the browser.
 */
public final class FileTypes {

    private enum Kind { PDF, PNG, JPEG, WEBP, ZIP_OFFICE, TEXT }

    private record Type(String contentType, Kind kind) {
    }

    private static final Map<String, Type> BY_EXTENSION = Map.ofEntries(
            Map.entry("pdf", new Type("application/pdf", Kind.PDF)),
            Map.entry("png", new Type("image/png", Kind.PNG)),
            Map.entry("jpg", new Type("image/jpeg", Kind.JPEG)),
            Map.entry("jpeg", new Type("image/jpeg", Kind.JPEG)),
            Map.entry("webp", new Type("image/webp", Kind.WEBP)),
            Map.entry("docx", new Type("application/vnd.openxmlformats-officedocument.wordprocessingml.document", Kind.ZIP_OFFICE)),
            Map.entry("xlsx", new Type("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", Kind.ZIP_OFFICE)),
            Map.entry("pptx", new Type("application/vnd.openxmlformats-officedocument.presentationml.presentation", Kind.ZIP_OFFICE)),
            Map.entry("csv", new Type("text/csv", Kind.TEXT)),
            Map.entry("txt", new Type("text/plain", Kind.TEXT)));

    public static final String ALLOWED = "PDF, PNG, JPG, WEBP, DOCX, XLSX, PPTX, CSV and TXT";

    private FileTypes() {
    }

    /** The content type to store, or empty when the name or the bytes are not an allowed kind of file. */
    public static Optional<String> detect(String fileName, byte[] content) {
        var type = BY_EXTENSION.get(extension(fileName));
        if (type == null || content == null || content.length == 0 || !matches(type.kind(), content)) {
            return Optional.empty();
        }
        return Optional.of(type.contentType());
    }

    static String extension(String fileName) {
        if (fileName == null) {
            return "";
        }
        int dot = fileName.lastIndexOf('.');
        return dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static boolean matches(Kind kind, byte[] b) {
        return switch (kind) {
            case PDF -> starts(b, "%PDF-".getBytes(StandardCharsets.US_ASCII));
            case PNG -> starts(b, new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A});
            case JPEG -> starts(b, new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF});
            case WEBP -> b.length >= 12 && starts(b, "RIFF".getBytes(StandardCharsets.US_ASCII))
                    && Arrays.equals(Arrays.copyOfRange(b, 8, 12), "WEBP".getBytes(StandardCharsets.US_ASCII));
            case ZIP_OFFICE -> starts(b, new byte[] {'P', 'K', 0x03, 0x04});
            case TEXT -> isText(b);
        };
    }

    private static boolean starts(byte[] b, byte[] prefix) {
        return b.length >= prefix.length && Arrays.equals(Arrays.copyOf(b, prefix.length), prefix);
    }

    private static boolean isText(byte[] b) {
        for (int i = 0; i < Math.min(b.length, 8192); i++) {
            if (b[i] == 0) {
                return false;
            }
        }
        return true;
    }

    /** A file name safe to keep and show: no folders, no control characters, at most 150 characters. */
    public static String cleanName(String fileName) {
        var name = fileName == null ? "file" : fileName.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}\"]", "").strip();
        if (name.isEmpty()) {
            name = "file";
        }
        return name.length() > 150 ? name.substring(name.length() - 150) : name;
    }

    /** The name used inside the storage key: letters, digits, dot, dash and underscore only. */
    public static String keyName(String fileName) {
        var safe = cleanName(fileName).replaceAll("[^A-Za-z0-9._-]", "_");
        safe = safe.replaceAll("^\\.+", "_");
        return safe.length() > 100 ? safe.substring(safe.length() - 100) : safe;
    }
}
