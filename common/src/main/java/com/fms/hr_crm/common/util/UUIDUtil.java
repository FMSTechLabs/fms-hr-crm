package com.fms.hr_crm.common.util;

import java.util.UUID;

/**
 * Utility methods for UUID generation across HR CRM services.
 */
public final class UUIDUtil {

    private UUIDUtil() {}

    /**
     * Generates a random UUID (version 4).
     * Use this for one-off identifiers such as tokens or correlation IDs.
     */
    public static UUID random() {
        return UUID.randomUUID();
    }
}