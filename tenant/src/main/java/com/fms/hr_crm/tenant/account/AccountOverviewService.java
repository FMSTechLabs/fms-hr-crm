package com.fms.hr_crm.tenant.account;

import com.fms.hr_crm.common.api.platform.TenantAccountApi;
import com.fms.hr_crm.tenant.model.dto.account.AccountOverviewResponse;
import com.fms.hr_crm.tenant.model.enums.UserStatus;
import com.fms.hr_crm.tenant.repository.ClientRepository;
import com.fms.hr_crm.tenant.repository.LeadRepository;
import com.fms.hr_crm.tenant.repository.PropertyRepository;
import com.fms.hr_crm.tenant.repository.TenantUserRepository;
import com.fms.hr_crm.tenant.service.LicenseGuard;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

/** The account area's overview: the subscription and what the agency uses of it, all counted from real data. */
@Service
@RequiredArgsConstructor
@Slf4j
public class AccountOverviewService {

    private final TenantAccountApi tenantAccountApi;
    private final TenantUserRepository userRepository;
    private final LeadRepository leadRepository;
    private final ClientRepository clientRepository;
    private final PropertyRepository propertyRepository;
    private final VoiceCallRepository voiceCallRepository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public AccountOverviewResponse overview(UUID tenantId) {
        log.debug("Account overview of tenant {}", tenantId);
        var subscription = tenantAccountApi.subscription(tenantId);
        var monthStart = LocalDate.now(clock).withDayOfMonth(1).atStartOfDay().toInstant(ZoneOffset.UTC);
        long callSeconds = voiceCallRepository.sumDurationSecSince(tenantId, monthStart);
        return new AccountOverviewResponse(
                subscription,
                userRepository.countByTenantIdAndStatus(tenantId, UserStatus.ACTIVE),
                userRepository.countByTenantIdAndStatus(tenantId, UserStatus.INVITED),
                userRepository.countByTenantIdAndRoleInAndStatusNot(tenantId, LicenseGuard.RECRUITER_SEATS, UserStatus.DELETED),
                subscription.maxRecruiters(),
                userRepository.countByTenantIdAndRoleInAndStatusNot(tenantId, LicenseGuard.VIEWER_SEATS, UserStatus.DELETED),
                subscription.maxViewers(),
                leadRepository.countByTenantId(tenantId),
                clientRepository.countByTenantId(tenantId),
                propertyRepository.countByTenantId(tenantId),
                (callSeconds + 59) / 60,
                null,
                subscription.storageLimitMb());
    }
}
