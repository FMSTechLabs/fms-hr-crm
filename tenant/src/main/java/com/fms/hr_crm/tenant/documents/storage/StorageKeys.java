package com.fms.hr_crm.tenant.documents.storage;

import java.util.regex.Pattern;

/** Checks storage keys: segments of letters, digits, dot, dash and underscore, never "." or "..". */
public final class StorageKeys {

    private static final Pattern SEGMENT = Pattern.compile("[A-Za-z0-9._-]{1,200}");

    private StorageKeys() {
    }

    public static String check(String key) {
        if (key == null || key.isBlank() || key.startsWith("/") || key.length() > 500) {
            throw new IllegalArgumentException("Invalid storage key");
        }
        for (var segment : key.split("/", -1)) {
            if (!SEGMENT.matcher(segment).matches() || segment.equals(".") || segment.equals("..")) {
                throw new IllegalArgumentException("Invalid storage key");
            }
        }
        return key;
    }
}
