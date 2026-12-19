package com.fms.hr_crm.platform.billing;

import com.fms.hr_crm.platform.event.PlatformAuditEvent;
import com.fms.hr_crm.platform.model.entity.Tenant;
import com.fms.hr_crm.platform.model.enums.AuditAction;
import com.fms.hr_crm.platform.plan.PlanCatalogue;
import com.fms.hr_crm.platform.repository.TenantRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

import static com.fms.hr_crm.platform.billing.SubscriptionStatus.ACTIVE;
import static com.fms.hr_crm.platform.billing.SubscriptionStatus.CANCELLED;
import static com.fms.hr_crm.platform.billing.SubscriptionStatus.EXPIRED;
import static com.fms.hr_crm.platform.billing.SubscriptionStatus.GRACE_PERIOD;
import static com.fms.hr_crm.platform.billing.SubscriptionStatus.PAST_DUE;
import static com.fms.hr_crm.platform.billing.SubscriptionStatus.SUSPENDED;
import static com.fms.hr_crm.platform.billing.SubscriptionStatus.TRIAL;

/**
 * Moves subscriptions between states ({@link SubscriptionTransitions}). The policy:
 * <ul>
 *   <li>a trial that ends unpaid goes to GRACE_PERIOD, a paid period that ends unpaid to PAST_DUE; both keep full
 *       access for the configured grace days;</li>
 *   <li>grace that runs out unpaid suspends (read-only), unless a payment is waiting for verification;</li>
 *   <li>a subscription suspended for the configured days expires (still read-only, data kept);</li>
 *   <li>a cancellation keeps access until the trial or paid period ends, then expires;</li>
 *   <li>a confirmed payment makes it ACTIVE for a new period, from whatever state.</li>
 * </ul>
 * Each method is one transaction; the tenant row mirrors the plan, limits and access end date.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SubscriptionLifecycle {

    private final SubscriptionRepository repository;
    private final TenantRepository tenantRepository;
    private final PlanCatalogue planCatalogue;
    private final PaymentRepository paymentRepository;
    private final BillingSettingsService settingsService;
    private final BillingNotices notices;
    private final SubscriptionAccessCache accessCache;
    private final ApplicationEventPublisher publisher;
    private final BillingClock clock;

    private LocalDateTime now() {
        return clock.now();
    }

    /** Starts the trial of a new tenant (its plan and trial end are already on the tenant). Does nothing twice. */
    @Transactional
    public Subscription startTrial(Tenant tenant) {
        return repository.findByTenantId(tenant.getId()).orElseGet(() -> {
            var s = new Subscription();
            s.setTenantId(tenant.getId());
            s.setPlanCode(tenant.getPlan());
            s.setStatus(TRIAL);
            s.setTrialEndsAt(tenant.getSubscriptionExpiresAt() != null ? tenant.getSubscriptionExpiresAt()
                    : now().plusDays(planCatalogue.find(tenant.getPlan()).map(p -> p.getTrialDays()).orElse(14)));
            log.info("Trial of {} started for tenant {}, ends {}", s.getPlanCode(), tenant.getId(), s.getTrialEndsAt());
            return repository.save(s);
        });
    }

    /**
     * Records a tenant that existed before subscriptions did: a TRIAL tenant keeps its trial, any other one is
     * treated as paid until its expiry date (or a month from now). Returns false when it already had one.
     */
    @Transactional
    public boolean recordExisting(UUID tenantId) {
        if (repository.existsByTenantId(tenantId)) {
            return false;
        }
        var tenant = tenantRepository.findById(tenantId).orElseThrow();
        var s = new Subscription();
        s.setTenantId(tenantId);
        s.setPlanCode(tenant.getPlan());
        var end = tenant.getSubscriptionExpiresAt();
        if (tenant.getStatus() == com.fms.hr_crm.platform.model.entity.TenantStatus.ACTIVE) {
            s.setStatus(ACTIVE);
            s.setCurrentPeriodStart(tenant.getCreatedAt());
            s.setCurrentPeriodEnd(end != null ? end : now().plusMonths(1));
        } else {
            s.setStatus(TRIAL);
            s.setTrialEndsAt(end != null ? end : now().plusDays(14));
        }
        repository.save(s);
        mirror(tenant, s);
        return true;
    }

    /** The tenant's subscription; a 400 when it has none. */
    @Transactional(readOnly = true)
    public Subscription require(UUID tenantId) {
        return repository.findByTenantId(tenantId)
                .orElseThrow(() -> new IllegalArgumentException("No subscription for tenant " + tenantId));
    }

    /**
     * A confirmed payment for this invoice: the subscription becomes ACTIVE on the invoice's plan and cycle. A renewal
     * paid before the old period ends continues from that end; otherwise the new period starts now. Returns the
     * period paid for.
     */
    @Transactional
    public Subscription paid(Invoice invoice, String actor) {
        var s = require(invoice.getTenantId());
        var from = s.getStatus();
        SubscriptionTransitions.check(from, ACTIVE);
        var now = now();
        var continues = invoice.getPurpose() == InvoicePurpose.RENEWAL && s.getCurrentPeriodEnd() != null
                && s.getCurrentPeriodEnd().isAfter(now) && invoice.getPlanCode().equals(s.getPlanCode());
        var start = continues ? s.getCurrentPeriodEnd() : now;
        var end = start.plusMonths(invoice.getBillingCycle().months());
        s.setPlanCode(invoice.getPlanCode());
        s.setBillingCycle(invoice.getBillingCycle());
        s.setCurrentPeriodStart(start);
        s.setCurrentPeriodEnd(end);
        s.setStatus(ACTIVE);
        s.setGraceEndsAt(null);
        s.setSuspendedAt(null);
        s.setCancelledAt(null);
        s.setEndedAt(null);
        invoice.setPeriodStart(start);
        invoice.setPeriodEnd(end);
        var tenant = tenantRepository.findById(s.getTenantId()).orElseThrow();
        planCatalogue.find(s.getPlanCode()).ifPresent(plan -> planCatalogue.applyLimits(tenant, plan));
        save(s, tenant, from, actor, "Paid " + invoice.getNumber() + ": " + s.getPlanCode() + " until " + end);
        return s;
    }

    /** The customer cancels: access continues until the trial or paid period ends, then it expires. */
    @Transactional
    public Subscription cancel(UUID tenantId, String actor) {
        var s = require(tenantId);
        if (s.getStatus() == CANCELLED) {
            return s;
        }
        var from = s.getStatus();
        SubscriptionTransitions.check(from, CANCELLED);
        s.setStatus(CANCELLED);
        s.setCancelledAt(now());
        var tenant = tenantRepository.findById(tenantId).orElseThrow();
        save(s, tenant, from, actor, "Cancelled; access until " + s.accessEndsAt());
        return s;
    }

    /** Takes back a cancellation that has not taken effect yet. */
    @Transactional
    public Subscription resume(UUID tenantId, String actor) {
        var s = require(tenantId);
        if (s.getStatus() != CANCELLED) {
            throw new IllegalStateException("Only a cancelled subscription can be resumed");
        }
        var to = s.everPaid() ? ACTIVE : TRIAL;
        SubscriptionTransitions.check(CANCELLED, to);
        s.setStatus(to);
        s.setCancelledAt(null);
        var tenant = tenantRepository.findById(tenantId).orElseThrow();
        save(s, tenant, CANCELLED, actor, "Cancellation taken back");
        return s;
    }

    /** Platform staff give paid time (e.g. paid outside the system): ACTIVE until the paid period is extended. */
    @Transactional
    public Subscription extend(UUID tenantId, int months, String actor) {
        if (months < 1 || months > 36) {
            throw new IllegalArgumentException("Months must be between 1 and 36");
        }
        var s = require(tenantId);
        var from = s.getStatus();
        SubscriptionTransitions.check(from, ACTIVE);
        var now = now();
        var base = s.getCurrentPeriodEnd() != null && s.getCurrentPeriodEnd().isAfter(now) ? s.getCurrentPeriodEnd() : now;
        if (s.getCurrentPeriodStart() == null || !base.equals(s.getCurrentPeriodEnd())) {
            s.setCurrentPeriodStart(now);
        }
        s.setCurrentPeriodEnd(base.plusMonths(months));
        s.setStatus(ACTIVE);
        s.setGraceEndsAt(null);
        s.setSuspendedAt(null);
        s.setCancelledAt(null);
        s.setEndedAt(null);
        var tenant = tenantRepository.findById(tenantId).orElseThrow();
        save(s, tenant, from, actor, "Extended by " + months + " month(s) until " + s.getCurrentPeriodEnd());
        return s;
    }

    /** Platform staff move the tenant to another plan without an invoice (negotiated deals, corrections). */
    @Transactional
    public Subscription changePlan(UUID tenantId, String planCode, String actor) {
        var plan = planCatalogue.require(planCode);
        var s = require(tenantId);
        s.setPlanCode(plan.getCode());
        var tenant = tenantRepository.findById(tenantId).orElseThrow();
        planCatalogue.applyLimits(tenant, plan);
        save(s, tenant, s.getStatus(), actor, "Plan set to " + plan.getCode());
        return s;
    }

    /** Platform staff move the end of the trial or paid period (correcting a date). */
    @Transactional
    public Subscription setAccessEnd(UUID tenantId, LocalDateTime end, String actor) {
        var s = require(tenantId);
        if (s.everPaid()) {
            s.setCurrentPeriodEnd(end);
        } else {
            s.setTrialEndsAt(end);
        }
        var tenant = tenantRepository.findById(tenantId).orElseThrow();
        save(s, tenant, s.getStatus(), actor, "Access end set to " + end);
        return s;
    }

    // ── daily steps (BillingJobs), each its own transaction ─────────────────────

    /** A trial that ended unpaid: grace starts. */
    @Transactional
    public void endTrial(UUID subscriptionId) {
        var s = repository.findById(subscriptionId).orElseThrow();
        if (s.getStatus() != TRIAL || s.getTrialEndsAt().isAfter(now())) {
            return;
        }
        var grace = settingsService.current().getGraceDays();
        s.setStatus(GRACE_PERIOD);
        s.setGraceEndsAt(s.getTrialEndsAt().plusDays(grace));
        var tenant = tenantRepository.findById(s.getTenantId()).orElseThrow();
        save(s, tenant, TRIAL, "system", "Trial ended; full access until " + s.getGraceEndsAt());
        notices.trialEnded(tenant, s);
    }

    /** A paid period that ended: expires if it was cancelled, otherwise past due with grace. */
    @Transactional
    public void endPeriod(UUID subscriptionId) {
        var s = repository.findById(subscriptionId).orElseThrow();
        var end = s.accessEndsAt();
        if (end == null || end.isAfter(now())) {
            return;
        }
        var tenant = tenantRepository.findById(s.getTenantId()).orElseThrow();
        if (s.getStatus() == CANCELLED) {
            s.setStatus(EXPIRED);
            s.setEndedAt(now());
            save(s, tenant, CANCELLED, "system", "Cancelled subscription ended");
            notices.ended(tenant, s);
        } else if (s.getStatus() == ACTIVE) {
            s.setStatus(PAST_DUE);
            s.setGraceEndsAt(end.plusDays(settingsService.current().getGraceDays()));
            save(s, tenant, ACTIVE, "system", "Renewal unpaid; full access until " + s.getGraceEndsAt());
            notices.pastDue(tenant, s);
        }
    }

    /** Grace ran out: read-only, unless the customer has a payment waiting for verification. */
    @Transactional
    public void endGrace(UUID subscriptionId) {
        var s = repository.findById(subscriptionId).orElseThrow();
        if ((s.getStatus() != PAST_DUE && s.getStatus() != GRACE_PERIOD) || s.getGraceEndsAt().isAfter(now())) {
            return;
        }
        if (paymentRepository.existsByTenantIdAndStatus(s.getTenantId(), PaymentStatus.PENDING_VERIFICATION)) {
            log.info("Tenant {} keeps full access: a payment is waiting for verification", s.getTenantId());
            return;
        }
        var from = s.getStatus();
        s.setStatus(SUSPENDED);
        s.setSuspendedAt(now());
        var tenant = tenantRepository.findById(s.getTenantId()).orElseThrow();
        save(s, tenant, from, "system", "Grace ended unpaid; read-only");
        notices.suspended(tenant, s);
    }

    /** Suspended long enough: expires (still read-only, data kept). */
    @Transactional
    public void expire(UUID subscriptionId) {
        var s = repository.findById(subscriptionId).orElseThrow();
        if (s.getStatus() != SUSPENDED) {
            return;
        }
        s.setStatus(EXPIRED);
        s.setEndedAt(now());
        var tenant = tenantRepository.findById(s.getTenantId()).orElseThrow();
        save(s, tenant, SUSPENDED, "system", "Suspended too long; expired");
        notices.ended(tenant, s);
    }

    /** Reminds the customer that the trial ends soon (once). */
    @Transactional
    public void remindTrialEnding(UUID subscriptionId) {
        var s = repository.findById(subscriptionId).orElseThrow();
        if (s.getStatus() != TRIAL || s.getTrialNoticeSentAt() != null) {
            return;
        }
        s.setTrialNoticeSentAt(now());
        repository.save(s);
        notices.trialEnding(tenantRepository.findById(s.getTenantId()).orElseThrow(), s);
    }

    private void save(Subscription s, Tenant tenant, SubscriptionStatus from, String actor, String details) {
        repository.save(s);
        mirror(tenant, s);
        accessCache.evict(s.getTenantId());
        log.info("Subscription of tenant {}: {} → {} ({})", s.getTenantId(), from, s.getStatus(), details);
        publisher.publishEvent(new PlatformAuditEvent(this, s.getTenantId(), actor, AuditAction.SUBSCRIPTION_STATUS_CHANGED,
                from + " → " + s.getStatus() + ": " + details));
    }

    /** Keeps the tenant row's plan and expiry in step (shown on platform screens). */
    private void mirror(Tenant tenant, Subscription s) {
        tenant.setPlan(s.getPlanCode());
        tenant.setSubscriptionExpiresAt(s.accessEndsAt());
        tenantRepository.save(tenant);
    }
}
