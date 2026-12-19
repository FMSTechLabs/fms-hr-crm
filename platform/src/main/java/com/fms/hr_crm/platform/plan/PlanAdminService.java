package com.fms.hr_crm.platform.plan;

import com.fms.hr_crm.platform.event.PlatformAuditEvent;
import com.fms.hr_crm.platform.model.dto.PlanRequest;
import com.fms.hr_crm.platform.model.dto.PlanResponse;
import com.fms.hr_crm.platform.model.enums.AuditAction;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Currency;
import java.util.EnumSet;
import java.util.Locale;
import java.util.UUID;

/**
 * Platform staff create and edit plans. A plan is never deleted (tenants may be on it): it is made inactive, so it is
 * no longer offered. Editing a plan does not change tenants already on it.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PlanAdminService {

    private final PlanRepository repository;
    private final ApplicationEventPublisher publisher;

    @Transactional
    public PlanResponse create(PlanRequest request, String actor) {
        if (repository.existsByCode(request.code())) {
            throw new IllegalStateException("A plan with code " + request.code() + " already exists");
        }
        var plan = new Plan();
        plan.setCode(request.code());
        apply(plan, request);
        var saved = repository.save(plan);
        log.info("Plan {} created by {}", saved.getCode(), actor);
        audit(actor, AuditAction.PLAN_CREATED, "Plan " + saved.getCode() + " ('" + saved.getName() + "') created");
        return PlanResponse.from(saved);
    }

    @Transactional
    public PlanResponse update(UUID planId, PlanRequest request, String actor) {
        var plan = repository.findById(planId).orElseThrow(() -> new IllegalArgumentException("Plan not found"));
        if (!plan.getCode().equals(request.code())) {
            throw new IllegalArgumentException("A plan's code can't change; tenants refer to it");
        }
        apply(plan, request);
        var saved = repository.save(plan);
        log.info("Plan {} updated by {}", saved.getCode(), actor);
        audit(actor, AuditAction.PLAN_UPDATED, "Plan " + saved.getCode() + " updated");
        return PlanResponse.from(saved);
    }

    private static void apply(Plan plan, PlanRequest r) {
        String currency;
        try {
            currency = Currency.getInstance(r.currency().trim().toUpperCase(Locale.ROOT)).getCurrencyCode();
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unknown currency: " + r.currency());
        }
        if (r.selfService() && r.monthlyPrice() == null) {
            throw new IllegalArgumentException("A plan customers buy online needs a monthly price");
        }
        plan.setName(r.name().trim());
        plan.setDescription(r.description());
        plan.setMonthlyPrice(r.monthlyPrice());
        plan.setAnnualPrice(r.annualPrice());
        plan.setCurrency(currency);
        plan.setTrialDays(r.trialDays());
        plan.setMaxUsers(r.maxUsers());
        plan.setMaxRecruiters(r.maxRecruiters());
        plan.setMaxViewers(r.maxViewers());
        plan.setMaxTeams(r.maxTeams());
        plan.setStorageLimitMb(r.storageLimitMb());
        plan.setAiMinutesPerMonth(r.aiMinutesPerMonth());
        plan.setAiCallsPerMonth(r.aiCallsPerMonth());
        plan.setSupportLevel(r.supportLevel());
        plan.setSelfService(r.selfService());
        plan.setHighlighted(r.highlighted());
        plan.setActive(r.active());
        plan.setSortOrder(r.sortOrder());
        plan.setFeatures(r.featureFlags() == null || r.featureFlags().isEmpty()
                ? EnumSet.noneOf(PlanFeature.class) : EnumSet.copyOf(r.featureFlags()));
        plan.setHighlights(r.features() == null ? new ArrayList<>()
                : new ArrayList<>(r.features().stream().map(String::trim).toList()));
    }

    private void audit(String actor, AuditAction action, String details) {
        publisher.publishEvent(new PlatformAuditEvent(this, null, actor, action, details));
    }
}
