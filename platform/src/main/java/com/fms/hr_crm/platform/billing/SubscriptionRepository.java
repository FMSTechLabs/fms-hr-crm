package com.fms.hr_crm.platform.billing;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SubscriptionRepository extends JpaRepository<Subscription, UUID> {

    Optional<Subscription> findByTenantId(UUID tenantId);

    boolean existsByTenantId(UUID tenantId);

    Page<Subscription> findByStatusIn(Collection<SubscriptionStatus> statuses, Pageable pageable);

    /** Trials that ran out. */
    List<Subscription> findByStatusAndTrialEndsAtBefore(SubscriptionStatus status, LocalDateTime before);

    /** Trials ending soon whose customer has not been told yet. */
    List<Subscription> findByStatusAndTrialNoticeSentAtIsNullAndTrialEndsAtBefore(SubscriptionStatus status,
                                                                                  LocalDateTime before);

    /** Paid (or cancelled) subscriptions whose period ends before the given time. */
    List<Subscription> findByStatusAndCurrentPeriodEndBefore(SubscriptionStatus status, LocalDateTime before);

    /** Past-due or trial-ended subscriptions whose grace ran out. */
    List<Subscription> findByStatusInAndGraceEndsAtBefore(Collection<SubscriptionStatus> statuses, LocalDateTime before);

    /** Suspended long enough to expire. */
    List<Subscription> findByStatusAndSuspendedAtBefore(SubscriptionStatus status, LocalDateTime before);

    List<Subscription> findByStatus(SubscriptionStatus status);
}
