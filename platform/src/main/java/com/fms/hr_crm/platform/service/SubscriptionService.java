package com.fms.hr_crm.platform.service;

import com.fms.hr_crm.platform.event.PlatformAuditEvent;
import com.fms.hr_crm.platform.mapper.TenantMapper;
import com.fms.hr_crm.platform.model.dto.TenantResponse;
import com.fms.hr_crm.platform.model.dto.UpdateSubscriptionRequest;
import com.fms.hr_crm.platform.model.entity.Tenant;
import com.fms.hr_crm.platform.plan.Plan;
import com.fms.hr_crm.platform.plan.PlanCatalogue;
import com.fms.hr_crm.platform.model.enums.AuditAction;
import com.fms.hr_crm.platform.repository.TenantRepository;
import com.fms.hr_crm.platform.util.TenantHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Manages tenant subscription plan and lifecycle (update, renew, cancel, upgrade, downgrade).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SubscriptionService {

    private final TenantRepository         tenantRepository;
    private final TenantHelper             tenantHelper;
    private final TenantMapper             tenantMapper;
    private final PlanCatalogue            planCatalogue;
    private final ApplicationEventPublisher publisher;

    /** Updates plan and/or expiry date. */
    @Transactional
    public TenantResponse updateSubscription(UUID tenantId, UpdateSubscriptionRequest request, String actor) {
        var tenant = tenantHelper.findOrThrow(tenantId);
        var oldPlan = tenant.getPlan();
        planCatalogue.applyLimits(tenant, planCatalogue.require(request.plan()));
        tenant.setSubscriptionExpiresAt(request.expiresAt());
        tenantRepository.save(tenant);
        log.info("Tenant {} subscription updated: {} → {}", tenantId, oldPlan, request.plan());
        publisher.publishEvent(new PlatformAuditEvent(this, tenantId, actor,
                AuditAction.SUBSCRIPTION_UPDATED,
                "Plan: " + oldPlan + " → " + request.plan() + ", expires: " + request.expiresAt()));
        return tenantMapper.toResponse(tenant);
    }

    /** Returns all tenants with subscription info, latest first. */
    public Page<TenantResponse> listSubscriptions(int page, int size) {
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return tenantRepository.findAll(pageable).map(tenantMapper::toResponse);
    }

    /** Extends the subscription expiry by the given number of months. */
    @Transactional
    public TenantResponse renew(UUID tenantId, int months, String actor) {
        var tenant = tenantHelper.findOrThrow(tenantId);
        var base = tenant.getSubscriptionExpiresAt() != null
                ? tenant.getSubscriptionExpiresAt() : LocalDateTime.now();
        var newExpiry = base.plusMonths(months);
        tenant.setSubscriptionExpiresAt(newExpiry);
        tenantRepository.save(tenant);
        log.info("Tenant {} subscription renewed by {} months, expires {}", tenantId, months, newExpiry);
        publisher.publishEvent(new PlatformAuditEvent(this, tenantId, actor,
                AuditAction.SUBSCRIPTION_RENEWED,
                "Renewed by " + months + " months, new expiry: " + newExpiry));
        return tenantMapper.toResponse(tenant);
    }

    /** Cancels the subscription — sets expiry to now so it lapses immediately. */
    @Transactional
    public TenantResponse cancel(UUID tenantId, String actor) {
        var tenant = tenantHelper.findOrThrow(tenantId);
        tenant.setSubscriptionExpiresAt(LocalDateTime.now());
        tenantRepository.save(tenant);
        log.info("Tenant {} subscription cancelled", tenantId);
        publisher.publishEvent(new PlatformAuditEvent(this, tenantId, actor,
                AuditAction.SUBSCRIPTION_CANCELLED,
                "Subscription cancelled for tenant '" + tenant.getName() + "'"));
        return tenantMapper.toResponse(tenant);
    }

    /** Upgrades to a higher plan (later in the plans' display order). Rejects if the target is not higher. */
    @Transactional
    public TenantResponse upgrade(UUID tenantId, String planCode, String actor) {
        var tenant = tenantHelper.findOrThrow(tenantId);
        var newPlan = planCatalogue.require(planCode);
        if (rank(newPlan) <= rank(tenant)) {
            throw new IllegalArgumentException(
                    "Cannot upgrade: target plan " + newPlan.getCode() + " is not higher than current " + tenant.getPlan());
        }
        return applyPlanChange(tenant, newPlan, actor, AuditAction.SUBSCRIPTION_UPGRADED);
    }

    /** Downgrades to a lower plan (earlier in the plans' display order). Rejects if the target is not lower. */
    @Transactional
    public TenantResponse downgrade(UUID tenantId, String planCode, String actor) {
        var tenant = tenantHelper.findOrThrow(tenantId);
        var newPlan = planCatalogue.require(planCode);
        if (rank(newPlan) >= rank(tenant)) {
            throw new IllegalArgumentException(
                    "Cannot downgrade: target plan " + newPlan.getCode() + " is not lower than current " + tenant.getPlan());
        }
        return applyPlanChange(tenant, newPlan, actor, AuditAction.SUBSCRIPTION_DOWNGRADED);
    }

    private int rank(Tenant tenant) {
        return planCatalogue.find(tenant.getPlan()).map(this::rank).orElse(Integer.MIN_VALUE);
    }

    private int rank(Plan plan) {
        return plan.getSortOrder();
    }

    private TenantResponse applyPlanChange(Tenant tenant, Plan newPlan,
                                            String actor, AuditAction action) {
        var oldPlan = tenant.getPlan();
        planCatalogue.applyLimits(tenant, newPlan);
        tenantRepository.save(tenant);
        log.info("Tenant {} plan changed: {} → {} ({})", tenant.getId(), oldPlan, newPlan.getCode(), action);
        publisher.publishEvent(new PlatformAuditEvent(this, tenant.getId(), actor, action,
                "Plan: " + oldPlan + " → " + newPlan.getCode()));
        return tenantMapper.toResponse(tenant);
    }
}
