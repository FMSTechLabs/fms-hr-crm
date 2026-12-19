package com.fms.hr_crm.platform.registration;

import com.fms.hr_crm.common.api.auth.UserAccountApi;
import com.fms.hr_crm.platform.event.PlatformAuditEvent;
import com.fms.hr_crm.platform.model.dto.CreateTenantRequest;
import com.fms.hr_crm.platform.model.dto.RegistrationRequest;
import com.fms.hr_crm.platform.model.dto.RegistrationResponse;
import com.fms.hr_crm.platform.model.entity.ProvisioningRunStatus;
import com.fms.hr_crm.platform.model.entity.SignupSource;
import com.fms.hr_crm.platform.model.entity.TenantProvisioningRun;
import com.fms.hr_crm.platform.model.enums.AuditAction;
import com.fms.hr_crm.platform.billing.SubscriptionLifecycle;
import com.fms.hr_crm.platform.plan.Plan;
import com.fms.hr_crm.platform.plan.PlanCatalogue;
import com.fms.hr_crm.platform.repository.TenantRepository;
import com.fms.hr_crm.platform.service.NewTenantDetails;
import com.fms.hr_crm.platform.service.TenantProvisioningService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Currency;
import java.util.Locale;

/**
 * A customer registers their agency on the public sign-up page: the tenant is created and provisioned like one from
 * the back office (schema, starting data, owner invited by email, trial), with the plan's limits.
 * <p>
 * Idempotent by the page's registration key: submitting the same form again returns the same registration. Bots
 * that fill the hidden honeypot field get an ordinary-looking answer and nothing is created. Provisioning errors are
 * recorded for platform staff and never shown to the public.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RegistrationService {

    private static final String SELF_SIGN_UP = UserAccountApi.SELF_SIGN_UP;

    static final String SETTING_UP = "SETTING_UP";
    static final String READY = "READY";
    static final String DELAYED = "DELAYED";

    private final TenantProvisioningService provisioningService;
    private final TenantRepository tenantRepository;
    private final PlanCatalogue planCatalogue;
    private final UserAccountApi userAccountApi;
    private final SubscriptionLifecycle subscriptions;
    private final ApplicationEventPublisher publisher;
    private final io.micrometer.core.instrument.MeterRegistry meters;

    /** Registers a new agency and provisions it. */
    public RegistrationResponse register(RegistrationRequest request) {
        if (request.website() != null && !request.website().isBlank()) {
            log.warn("Sign-up with the honeypot filled in ignored ({})", request);
            meters.counter(com.fms.hr_crm.common.observability.MetricNames.SIGN_UPS, "result", "spam").increment();
            return new RegistrationResponse(READY, request.companyName().trim(), request.email(),
                    planCatalogue.find(request.plan()).map(Plan::getTrialDays).orElse(14));
        }
        var earlier = provisioningService.findByRegistrationKey(request.registrationKey());
        if (earlier.isPresent()) {
            log.info("Sign-up {} submitted again", request.registrationKey());
            meters.counter(com.fms.hr_crm.common.observability.MetricNames.SIGN_UPS, "result", "repeat").increment();
            return response(earlier.get());
        }

        var plan = planCatalogue.selfService(request.plan())
                .orElseThrow(() -> new IllegalArgumentException("This plan cannot be bought online. Please contact us."));
        var timezone = zone(request.timezone());
        var currency = currency(request.currency());
        var companyName = request.companyName().trim();
        var email = request.email().trim();
        if (tenantRepository.existsByName(companyName)) {
            throw new IllegalStateException("An agency called '" + companyName + "' is already registered. "
                    + "Sign in, or choose a different name.");
        }
        if (!userAccountApi.mayOwnNewTenant(email)) {
            throw new IllegalStateException("This email address cannot register a new agency. "
                    + "Sign in, or use a different address.");
        }

        var now = LocalDateTime.now();
        var details = new NewTenantDetails(SELF_SIGN_UP, request.registrationKey(), timezone, currency, tenant -> {
            planCatalogue.applyTrial(tenant, plan, now);
            tenant.setSignupSource(SignupSource.SELF_SIGN_UP);
            tenant.setCountry(request.country().trim());
            tenant.setContactPhone(request.phone().trim());
            tenant.setTermsAcceptedAt(now);
        });
        var createRequest = new CreateTenantRequest(companyName, plan.getCode(), email,
                request.firstName().trim(), request.lastName().trim());
        com.fms.hr_crm.platform.model.entity.Tenant tenant;
        try {
            tenant = provisioningService.register(createRequest, details);
            subscriptions.startTrial(tenant);
        } catch (DataIntegrityViolationException e) {
            // the same form submitted twice at once, or a name taken a moment ago
            return provisioningService.findByRegistrationKey(request.registrationKey())
                    .map(this::response)
                    .orElseThrow(() -> new IllegalStateException("An agency called '" + companyName
                            + "' is already registered. Sign in, or choose a different name."));
        }
        log.info("Agency '{}' signed up for {} (tenant {})", companyName, plan.getCode(), tenant.getId());
        meters.counter(com.fms.hr_crm.common.observability.MetricNames.SIGN_UPS, "result", "created").increment();
        publisher.publishEvent(new PlatformAuditEvent(this, tenant.getId(), SELF_SIGN_UP, AuditAction.TENANT_CREATED,
                "Tenant '" + companyName + "' registered online (plan=" + plan.getCode() + ")"));

        var provisioning = provisioningService.provision(tenant.getId());
        if (provisioning.failedStep() != null) {
            log.error("Sign-up of tenant {} stopped at {}; platform staff can retry it", tenant.getId(),
                    provisioning.failedStep());
        }
        return provisioningService.findByRegistrationKey(request.registrationKey())
                .map(this::response)
                .orElseThrow();
    }

    /** Where a registration stands, by the key its page sent. */
    public RegistrationResponse status(String registrationKey) {
        return provisioningService.findByRegistrationKey(registrationKey)
                .map(this::response)
                .orElseThrow(() -> new IllegalArgumentException("No registration found"));
    }

    private RegistrationResponse response(TenantProvisioningRun run) {
        var status = run.getStatus() == ProvisioningRunStatus.SUCCEEDED ? READY
                : run.getStatus() == ProvisioningRunStatus.FAILED ? DELAYED : SETTING_UP;
        var tenant = tenantRepository.findById(run.getTenantId());
        var name = tenant.map(t -> t.getName()).orElse("");
        var trialDays = tenant.flatMap(t -> planCatalogue.find(t.getPlan())).map(Plan::getTrialDays).orElse(14);
        return new RegistrationResponse(status, name, run.getAdminEmail(), trialDays);
    }

    private static String zone(String value) {
        try {
            return ZoneId.of(value.trim()).getId();
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("Unknown time zone: " + value);
        }
    }

    private static String currency(String value) {
        try {
            return Currency.getInstance(value.trim().toUpperCase(Locale.ROOT)).getCurrencyCode();
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unknown currency: " + value);
        }
    }
}
