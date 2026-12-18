package com.fms.hr_crm.common.tenant;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The tenant the current thread works for. Set only from a verified access token ({@link TenantContextFilter}) or by
 * background work through {@link TenantExecutor}; never from request parameters. Always scoped: {@link #callAs}
 * restores what was there before, even when the work throws, so a pooled thread never keeps a tenant.
 */
public final class TenantContext {

    /** The active tenant and its schema. */
    public record Scope(UUID tenantId, String schema) {}

    private static final ThreadLocal<Scope> CURRENT = new ThreadLocal<>();

    private TenantContext() {
    }

    public static Optional<Scope> current() {
        return Optional.ofNullable(CURRENT.get());
    }

    public static Optional<UUID> currentTenantId() {
        return current().map(Scope::tenantId);
    }

    /** The schema queries should run in: the tenant's, or {@link TenantSchemas#NONE} outside a tenant. */
    public static String currentSchema() {
        return current().map(Scope::schema).orElse(TenantSchemas.NONE);
    }

    /** Runs {@code work} as {@code tenantId}, then puts back whatever tenant (or none) was active before. */
    public static <T> T callAs(UUID tenantId, Supplier<T> work) {
        var previous = CURRENT.get();
        CURRENT.set(new Scope(tenantId, TenantSchemas.forTenant(tenantId)));
        try {
            return work.get();
        } finally {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }

    public static void runAs(UUID tenantId, Runnable work) {
        callAs(tenantId, () -> {
            work.run();
            return null;
        });
    }
}
