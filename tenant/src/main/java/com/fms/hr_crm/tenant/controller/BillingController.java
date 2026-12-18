package com.fms.hr_crm.tenant.controller;

import com.fms.hr_crm.common.api.platform.TenantBillingApi.BillingOverview;
import com.fms.hr_crm.common.api.platform.TenantBillingApi.InvoiceView;
import com.fms.hr_crm.common.api.platform.TenantBillingApi.PaymentView;
import com.fms.hr_crm.common.api.platform.TenantBillingApi.SubscriptionView;
import com.fms.hr_crm.tenant.billing.BillingRequests;
import com.fms.hr_crm.tenant.billing.TenantBillingService;
import com.fms.hr_crm.tenant.security.TenantUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** The agency's billing: subscription, invoices, choosing a plan and reporting payments. */
@RestController
@RequestMapping("/api/tenant/billing")
@RequiredArgsConstructor
public class BillingController {

    private final TenantBillingService billingService;

    @GetMapping("/overview")
    public BillingOverview overview(@AuthenticationPrincipal TenantUser user) {
        return billingService.overview(user);
    }

    @GetMapping("/usage")
    public java.util.List<com.fms.hr_crm.tenant.billing.UsageMeter> usage(@AuthenticationPrincipal TenantUser user) {
        return billingService.usage(user);
    }

    @GetMapping("/invoices")
    public List<InvoiceView> invoices(@AuthenticationPrincipal TenantUser user) {
        return billingService.invoices(user);
    }

    @GetMapping("/invoices/{id}/pdf")
    public ResponseEntity<byte[]> invoicePdf(@PathVariable UUID id, @AuthenticationPrincipal TenantUser user) {
        var pdf = billingService.invoicePdf(user, id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + pdf.fileName() + "\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf.content());
    }

    @PostMapping("/plan")
    public InvoiceView choosePlan(@Valid @RequestBody BillingRequests.ChoosePlan body,
                                  @AuthenticationPrincipal TenantUser user) {
        return billingService.choosePlan(user, body.plan(), body.billingCycle());
    }

    @PostMapping("/invoices/{id}/payments")
    public PaymentView reportPayment(@PathVariable UUID id, @Valid @RequestBody BillingRequests.ReportPayment body,
                                     @AuthenticationPrincipal TenantUser user) {
        return billingService.submitPayment(user, id, body.reference(), body.paidOn());
    }

    @PostMapping("/cancel")
    public SubscriptionView cancel(@AuthenticationPrincipal TenantUser user) {
        return billingService.cancel(user);
    }

    @PostMapping("/resume")
    public SubscriptionView resume(@AuthenticationPrincipal TenantUser user) {
        return billingService.resume(user);
    }
}
