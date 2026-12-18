package com.fms.hr_crm.platform.api;

import com.fms.hr_crm.common.api.platform.TenantAccountApi;
import com.fms.hr_crm.platform.account.AccountRequestService;
import com.fms.hr_crm.platform.plan.Plan;
import com.fms.hr_crm.platform.plan.PlanCatalogue;
import com.fms.hr_crm.platform.repository.AuditLogRepository;
import com.fms.hr_crm.platform.util.TenantHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** The platform side of a tenant's own account area. */
@Service
@RequiredArgsConstructor
@Slf4j
public class TenantAccountApiAdapter implements TenantAccountApi {

    private static final int MAX_PAGE = 100;

    private final TenantHelper tenantHelper;
    private final PlanCatalogue planCatalogue;
    private final AccountRequestService accountRequestService;
    private final AuditLogRepository auditLogRepository;

    @Override
    @Transactional(readOnly = true)
    public Subscription subscription(UUID tenantId) {
        var tenant = tenantHelper.findOrThrow(tenantId);
        var plan = planCatalogue.find(tenant.getPlan());
        return new Subscription(tenant.getPlan(),
                plan.map(Plan::getName).orElse(tenant.getPlan()),
                plan.map(Plan::getMonthlyPrice).orElse(null),
                plan.map(Plan::getCurrency).orElse(null),
                tenant.getStatus().name(), tenant.getSubscriptionExpiresAt(), tenant.getMaxRecruiters(),
                tenant.getMaxViewers(), tenant.getStorageLimitMb(), tenant.getCreatedAt());
    }

    @Override
    public AccountRequestView createRequest(UUID tenantId, String requestedBy, String type, String subject,
                                            String message) {
        return accountRequestService.create(tenantId, requestedBy, type, subject, message);
    }

    @Override
    public AccountRequestView withdrawRequest(UUID tenantId, UUID requestId, String actor) {
        return accountRequestService.withdraw(tenantId, requestId, actor);
    }

    @Override
    public List<AccountRequestView> requests(UUID tenantId) {
        return accountRequestService.forTenant(tenantId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AuditEntry> auditHistory(UUID tenantId, int page, int size) {
        var pageable = PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, MAX_PAGE)),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        log.debug("Audit history of tenant {} (page {})", tenantId, page);
        return auditLogRepository.findByTenantId(tenantId, pageable).stream()
                .map(a -> new AuditEntry(a.getActorEmail(), a.getAction(), a.getDetails(), a.getCreatedAt()))
                .toList();
    }
}
