package com.fms.hr_crm.platform.billing;

import com.fms.hr_crm.common.api.platform.PlanLimits;
import com.fms.hr_crm.common.api.platform.SubscriptionAccess;
import com.fms.hr_crm.platform.plan.PlanCatalogue;
import com.fms.hr_crm.platform.repository.TenantRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * What a tenant may do: writable or read-only by its subscription status, its plan's features, and its limits (the
 * tenant's own seat and storage limits, the plan's others). A tenant without a subscription row (none yet) is
 * writable on its plan.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SubscriptionAccessService {

    private final SubscriptionRepository subscriptionRepository;
    private final TenantRepository tenantRepository;
    private final PlanCatalogue planCatalogue;
    private final SubscriptionAccessCache cache;

    public SubscriptionAccess access(UUID tenantId) {
        return cache.get(tenantId, this::load);
    }

    @Transactional(readOnly = true)
    public SubscriptionAccess load(UUID tenantId) {
        var tenant = tenantRepository.findById(tenantId).orElse(null);
        if (tenant == null) {
            return new SubscriptionAccess("NONE", null, false, "Unknown organisation", Set.of(), PlanLimits.unlimited());
        }
        var subscription = subscriptionRepository.findByTenantId(tenantId);
        var planCode = subscription.map(Subscription::getPlanCode).orElse(tenant.getPlan());
        var plan = planCatalogue.find(planCode);
        Set<String> features = plan.map(p -> p.getFeatures().stream().map(Enum::name).collect(Collectors.toUnmodifiableSet()))
                .orElse(Set.of());
        var limits = new PlanLimits(plan.map(p -> p.getMaxUsers()).orElse(null), tenant.getMaxRecruiters(),
                tenant.getMaxViewers(), plan.map(p -> p.getMaxTeams()).orElse(null), tenant.getStorageLimitMb(),
                plan.map(p -> p.getAiMinutesPerMonth()).orElse(null), plan.map(p -> p.getAiCallsPerMonth()).orElse(null));
        var status = subscription.map(Subscription::getStatus).orElse(SubscriptionStatus.TRIAL);
        var writable = status.writable();
        var message = subscription.filter(s -> !writable).map(SubscriptionViews::message).orElse(null);
        log.debug("Access of tenant {}: {} on {}", tenantId, status, planCode);
        return new SubscriptionAccess(status.name(), planCode, writable, message, features, limits);
    }
}
