package com.fms.hr_crm.platform.billing;

import com.fms.hr_crm.platform.billing.dto.PlatformInvoiceView;
import com.fms.hr_crm.platform.billing.dto.PlatformPaymentView;
import com.fms.hr_crm.platform.billing.dto.PlatformSubscriptionView;
import com.fms.hr_crm.platform.model.entity.Tenant;
import com.fms.hr_crm.platform.plan.Plan;
import com.fms.hr_crm.platform.plan.PlanCatalogue;
import com.fms.hr_crm.platform.repository.TenantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** Billing lists for platform staff, with tenant names. */
@Service
@RequiredArgsConstructor
public class PlatformBillingQueries {

    private final PaymentService paymentService;
    private final InvoiceService invoiceService;
    private final InvoiceRepository invoiceRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final TenantRepository tenantRepository;
    private final PlanCatalogue planCatalogue;

    @Transactional(readOnly = true)
    public List<PlatformPaymentView> payments(PaymentStatus status) {
        var payments = paymentService.byStatus(status);
        var names = names(payments.stream().map(Payment::getTenantId).toList());
        var invoices = invoiceRepository.findAllById(payments.stream().map(Payment::getInvoiceId).toList()).stream()
                .collect(Collectors.toMap(Invoice::getId, Invoice::getNumber));
        return payments.stream().map(p -> new PlatformPaymentView(p.getTenantId(), names.get(p.getTenantId()),
                SubscriptionViews.of(p, invoices.get(p.getInvoiceId())))).toList();
    }

    @Transactional(readOnly = true)
    public Page<PlatformInvoiceView> invoices(InvoiceStatus status, int page, int size) {
        return invoiceService.list(status, page, size)
                .map(i -> new PlatformInvoiceView(i.getTenantId(), i.getVoidReason(), SubscriptionViews.of(i)));
    }

    @Transactional(readOnly = true)
    public Page<PlatformSubscriptionView> subscriptions(List<SubscriptionStatus> statuses, int page, int size) {
        var filter = statuses == null || statuses.isEmpty() ? EnumSet.allOf(SubscriptionStatus.class) : EnumSet.copyOf(statuses);
        var subscriptions = subscriptionRepository.findByStatusIn(filter,
                PageRequest.of(page, Math.min(size, 100), Sort.by(Sort.Direction.DESC, "updatedAt")));
        var names = names(subscriptions.map(Subscription::getTenantId).toList());
        return subscriptions.map(s -> new PlatformSubscriptionView(s.getTenantId(), names.get(s.getTenantId()),
                SubscriptionViews.of(s, planCatalogue.find(s.getPlanCode()).map(Plan::getName).orElse(s.getPlanCode()))));
    }

    private Map<UUID, String> names(List<UUID> tenantIds) {
        return tenantRepository.findAllById(tenantIds).stream()
                .collect(Collectors.toMap(Tenant::getId, Tenant::getName, (a, b) -> a));
    }

}
