package com.fms.hr_crm.platform.billing;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static com.fms.hr_crm.platform.billing.SubscriptionStatus.ACTIVE;
import static com.fms.hr_crm.platform.billing.SubscriptionStatus.CANCELLED;
import static com.fms.hr_crm.platform.billing.SubscriptionStatus.GRACE_PERIOD;
import static com.fms.hr_crm.platform.billing.SubscriptionStatus.PAST_DUE;
import static com.fms.hr_crm.platform.billing.SubscriptionStatus.SUSPENDED;
import static com.fms.hr_crm.platform.billing.SubscriptionStatus.TRIAL;

/**
 * The daily billing pass: trial reminders, renewal invoices, then the state changes of {@link SubscriptionLifecycle}.
 * Each subscription is its own transaction, so one failure does not stop the rest, and running it twice in a day
 * changes nothing the second time.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BillingDailyRun {

    private final SubscriptionRepository repository;
    private final SubscriptionLifecycle lifecycle;
    private final InvoiceService invoiceService;
    private final BillingSettingsService settingsService;
    private final BillingClock clock;
    private final com.fms.hr_crm.platform.billing.usage.UsageMeteringService usage;

    public record Result(int trialReminders, int renewalInvoices, int trialsEnded, int periodsEnded,
                         int suspended, int expired, int failures, int usageFailures) {}

    public Result run() {
        var now = clock.now();
        var settings = settingsService.current();
        var failures = new int[1];

        var reminders = each(ids(repository.findByStatusAndTrialNoticeSentAtIsNullAndTrialEndsAtBefore(TRIAL,
                now.plusDays(settings.getTrialNoticeDays()))), lifecycle::remindTrialEnding, failures);
        var renewals = each(ids(repository.findByStatusAndCurrentPeriodEndBefore(ACTIVE,
                now.plusDays(settings.getRenewalNoticeDays()))), invoiceService::issueRenewal, failures);
        var trials = each(ids(repository.findByStatusAndTrialEndsAtBefore(TRIAL, now)), lifecycle::endTrial, failures);
        var periods = each(concat(ids(repository.findByStatusAndCurrentPeriodEndBefore(ACTIVE, now)),
                ids(repository.findByStatus(CANCELLED))), lifecycle::endPeriod, failures);
        var suspended = each(ids(repository.findByStatusInAndGraceEndsAtBefore(EnumSet.of(PAST_DUE, GRACE_PERIOD), now)),
                lifecycle::endGrace, failures);
        var expired = each(ids(repository.findByStatusAndSuspendedAtBefore(SUSPENDED,
                now.minusDays(settings.getExpireAfterDays()))), lifecycle::expire, failures);

        var usageFailures = usage.recordAll();
        var result = new Result(reminders, renewals, trials, periods, suspended, expired, failures[0], usageFailures);
        log.info("Daily billing run done: {}", result);
        return result;
    }

    private static List<UUID> ids(List<Subscription> subscriptions) {
        return subscriptions.stream().map(Subscription::getId).toList();
    }

    private static List<UUID> concat(List<UUID> a, List<UUID> b) {
        return java.util.stream.Stream.concat(a.stream(), b.stream()).toList();
    }

    private int each(List<UUID> ids, Consumer<UUID> step, int[] failures) {
        for (var id : ids) {
            try {
                step.accept(id);
            } catch (RuntimeException e) {
                failures[0]++;
                log.error("Billing step failed for subscription {}: {}", id, e.getMessage());
                log.debug("Billing step failure detail", e);
            }
        }
        return ids.size();
    }
}
