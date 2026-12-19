package com.fms.hr_crm.tenant.billing;

import com.fms.hr_crm.common.api.platform.TenantBillingApi;
import com.fms.hr_crm.common.api.platform.TenantBillingApi.BillingOverview;
import com.fms.hr_crm.common.api.platform.TenantBillingApi.InvoicePdf;
import com.fms.hr_crm.common.api.platform.TenantBillingApi.InvoiceView;
import com.fms.hr_crm.common.api.platform.TenantBillingApi.PaymentView;
import com.fms.hr_crm.common.api.platform.TenantBillingApi.SubscriptionView;
import com.fms.hr_crm.common.model.UserRole;
import com.fms.hr_crm.tenant.security.TenantUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** The agency's own billing, always for the signed-in user's tenant. Cancelling is for owners only. */
@Service
@RequiredArgsConstructor
@Slf4j
public class TenantBillingService {

    private final TenantBillingApi billingApi;
    private final com.fms.hr_crm.common.api.platform.SubscriptionAccessApi accessApi;
    private final TenantUsageService usageService;

    /** Usage against the plan's limits, with a warning at 80% or more. */
    public List<UsageMeter> usage(TenantUser user) {
        var tenantId = user.getTenantId();
        return UsageMeter.all(usageService.usage(tenantId), accessApi.access(tenantId).limits());
    }

    public BillingOverview overview(TenantUser user) {
        return billingApi.overview(user.getTenantId());
    }

    public List<InvoiceView> invoices(TenantUser user) {
        return billingApi.invoices(user.getTenantId());
    }

    public InvoicePdf invoicePdf(TenantUser user, UUID invoiceId) {
        return billingApi.invoicePdf(user.getTenantId(), invoiceId);
    }

    public InvoiceView choosePlan(TenantUser user, String plan, String billingCycle) {
        log.info("{} chooses plan {} ({}) for tenant {}", user.getEmail(), plan, billingCycle, user.getTenantId());
        return billingApi.choosePlan(user.getTenantId(), plan, billingCycle, user.getEmail());
    }

    public PaymentView submitPayment(TenantUser user, UUID invoiceId, String reference, LocalDate paidOn) {
        log.info("{} reports a payment for invoice {} of tenant {}", user.getEmail(), invoiceId, user.getTenantId());
        return billingApi.submitPayment(user.getTenantId(), invoiceId, reference, paidOn, user.getEmail());
    }

    public SubscriptionView cancel(TenantUser user) {
        requireOwner(user);
        log.info("{} cancels the subscription of tenant {}", user.getEmail(), user.getTenantId());
        return billingApi.cancel(user.getTenantId(), user.getEmail());
    }

    public SubscriptionView resume(TenantUser user) {
        requireOwner(user);
        log.info("{} resumes the subscription of tenant {}", user.getEmail(), user.getTenantId());
        return billingApi.resume(user.getTenantId(), user.getEmail());
    }

    private static void requireOwner(TenantUser user) {
        if (!UserRole.TENANT_OWNER.name().equals(user.getRole())) {
            throw new AccessDeniedException("Only an owner can cancel or resume the subscription");
        }
    }
}
