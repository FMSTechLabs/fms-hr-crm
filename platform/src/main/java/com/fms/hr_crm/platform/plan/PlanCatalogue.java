package com.fms.hr_crm.platform.plan;

import com.fms.hr_crm.platform.model.dto.PlanResponse;
import com.fms.hr_crm.platform.model.entity.Tenant;
import com.fms.hr_crm.platform.model.entity.TenantPlan;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** The configured plans ({@link PlanProperties}): what the pricing page lists and what a new tenant gets. */
@Service
@RequiredArgsConstructor
@EnableConfigurationProperties(PlanProperties.class)
@Slf4j
public class PlanCatalogue {

    private final PlanProperties properties;

    /** Every plan, in display order. */
    public List<PlanResponse> list() {
        return properties.catalogue().stream().map(PlanCatalogue::toResponse).toList();
    }

    /** The configured plan with this code, if there is one. */
    public Optional<PlanProperties.Plan> find(TenantPlan code) {
        return properties.catalogue().stream().filter(p -> p.code() == code).findFirst();
    }

    /** The plan a customer may sign up for themselves, if this one is. */
    public Optional<PlanProperties.Plan> selfService(TenantPlan code) {
        return properties.catalogue().stream()
                .filter(p -> p.code() == code && p.selfService())
                .findFirst();
    }

    public int trialDays() {
        return properties.trialDays();
    }

    /** Gives a new tenant the plan's limits and a trial that ends {@link #trialDays()} from now. */
    public void applyTrial(Tenant tenant, PlanProperties.Plan plan, LocalDateTime now) {
        tenant.setPlan(plan.code());
        tenant.setMaxRecruiters(plan.maxRecruiters());
        tenant.setMaxViewers(plan.maxViewers());
        tenant.setStorageLimitMb(plan.storageLimitMb());
        tenant.setSubscriptionExpiresAt(now.plusDays(properties.trialDays()));
        log.debug("Trial of plan {} for tenant '{}' ends {}", plan.code(), tenant.getName(),
                tenant.getSubscriptionExpiresAt());
    }

    private static PlanResponse toResponse(PlanProperties.Plan p) {
        return new PlanResponse(p.code().name(), p.name(), p.description(), p.monthlyPrice(), p.currency(),
                p.maxRecruiters(), p.maxViewers(), p.storageLimitMb(), p.selfService(), p.highlighted(), p.features());
    }
}
