package com.fms.hr_crm.tenant.billing;

import com.fms.hr_crm.common.api.tenant.TenantUsage;
import com.fms.hr_crm.tenant.model.enums.UserStatus;
import com.fms.hr_crm.tenant.repository.TeamRepository;
import com.fms.hr_crm.tenant.repository.TenantUserRepository;
import com.fms.hr_crm.tenant.service.LicenseGuard;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

/** Counts what a tenant uses, for its plan limits. Must run with the tenant's schema selected. */
@Service
@RequiredArgsConstructor
@Slf4j
public class TenantUsageService {

    private final TenantUserRepository users;
    private final TeamRepository teams;
    private final VoiceCallRepository calls;
    private final Clock clock;
    private final com.fms.hr_crm.tenant.documents.DocumentRepository documents;

    @Transactional(readOnly = true)
    public TenantUsage usage(UUID tenantId) {
        var since = monthStart();
        var usage = new TenantUsage(
                users.countByTenantIdAndStatusNot(tenantId, UserStatus.DELETED),
                users.countByTenantIdAndRoleInAndStatusNot(tenantId, LicenseGuard.RECRUITER_SEATS, UserStatus.DELETED),
                users.countByTenantIdAndRoleInAndStatusNot(tenantId, LicenseGuard.VIEWER_SEATS, UserStatus.DELETED),
                teams.countByTenantId(tenantId),
                calls.sumDurationSecSince(tenantId, since),
                calls.countByTenantIdAndQueuedAtGreaterThanEqual(tenantId, since),
                documents.sumSizeBytes(tenantId));
        log.debug("Usage of tenant {}: {}", tenantId, usage);
        return usage;
    }

    /** The first moment of this calendar month, in UTC. */
    public Instant monthStart() {
        return LocalDate.now(clock.withZone(ZoneOffset.UTC)).withDayOfMonth(1).atStartOfDay().toInstant(ZoneOffset.UTC);
    }
}
