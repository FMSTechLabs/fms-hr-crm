package com.fms.hr_crm.common.api.platform;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * What a tenant's own account area needs from the platform module (implemented there): its subscription, its
 * requests to the platform team, and its audit history. Callers pass the tenant from the signed-in user's token.
 */
public interface TenantAccountApi {

    Subscription subscription(UUID tenantId);

    /**
     * Raises a request to the platform team. Only one data export and one cancellation may be open at a time.
     *
     * @param type SUPPORT, DATA_EXPORT or CANCELLATION
     */
    AccountRequestView createRequest(UUID tenantId, String requestedBy, String type, String subject, String message);

    /** Withdraws an open request of this tenant. */
    AccountRequestView withdrawRequest(UUID tenantId, UUID requestId, String actor);

    /** This tenant's requests, newest first. */
    List<AccountRequestView> requests(UUID tenantId);

    /** The latest entries of this tenant's audit history, newest first. */
    List<AuditEntry> auditHistory(UUID tenantId, int page, int size);

    /**
     * @param planName    as on the pricing page
     * @param monthlyPrice null when the plan is priced by agreement
     * @param expiresAt   end of the trial or of the paid period; null means no end
     * @param maxRecruiters null means unlimited (likewise the other limits)
     */
    record Subscription(String plan, String planName, BigDecimal monthlyPrice, String currency, String status,
                        LocalDateTime expiresAt, Integer maxRecruiters, Integer maxViewers, Long storageLimitMb,
                        LocalDateTime createdAt) {}

    record AccountRequestView(UUID id, String type, String status, String subject, String message,
                              String requestedBy, String resolutionNote, LocalDateTime createdAt,
                              LocalDateTime resolvedAt) {}

    record AuditEntry(String actor, String action, String details, LocalDateTime at) {}
}
