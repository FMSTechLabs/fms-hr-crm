package com.fms.hr_crm.platform.plan;

import com.fms.hr_crm.platform.model.dto.PlanResponse;
import com.fms.hr_crm.platform.model.entity.Tenant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** The plans ({@link Plan}): what the pricing page lists, and what a tenant on a plan gets. */
@Service
@RequiredArgsConstructor
@Slf4j
public class PlanCatalogue {

    private final PlanRepository repository;

    /** Plans offered now, in display order (the public pricing page). */
    @Transactional(readOnly = true)
    public List<PlanResponse> offered() {
        return repository.findAllByActiveTrueOrderBySortOrderAscNameAsc().stream().map(PlanResponse::from).toList();
    }

    /** Every plan, offered or not (platform staff). */
    @Transactional(readOnly = true)
    public List<PlanResponse> all() {
        return repository.findAllByOrderBySortOrderAscNameAsc().stream().map(PlanResponse::from).toList();
    }

    /** The plan with this code, offered or not. */
    @Transactional(readOnly = true)
    public Optional<Plan> find(String code) {
        return code == null ? Optional.empty() : repository.findByCode(code.trim().toUpperCase(Locale.ROOT));
    }

    /** The plan with this code, or a 400 for an unknown one. */
    @Transactional(readOnly = true)
    public Plan require(String code) {
        return find(code).orElseThrow(() -> new IllegalArgumentException("Unknown plan: " + code));
    }

    /** The plan a customer may buy themselves, if this one is offered that way. */
    @Transactional(readOnly = true)
    public Optional<Plan> selfService(String code) {
        return find(code).filter(p -> p.isActive() && p.isSelfService());
    }

    /** Copies the plan's limits onto the tenant (its effective limits from now on). */
    public void applyLimits(Tenant tenant, Plan plan) {
        tenant.setPlan(plan.getCode());
        tenant.setMaxRecruiters(plan.getMaxRecruiters());
        tenant.setMaxViewers(plan.getMaxViewers());
        tenant.setStorageLimitMb(plan.getStorageLimitMb());
        log.debug("Tenant '{}' now has the limits of plan {}", tenant.getName(), plan.getCode());
    }

    /** Gives a new tenant the plan's limits and a trial that ends after the plan's trial days. */
    public void applyTrial(Tenant tenant, Plan plan, LocalDateTime now) {
        applyLimits(tenant, plan);
        tenant.setSubscriptionExpiresAt(now.plusDays(plan.getTrialDays()));
        log.debug("Trial of plan {} for tenant '{}' ends {}", plan.getCode(), tenant.getName(),
                tenant.getSubscriptionExpiresAt());
    }
}
