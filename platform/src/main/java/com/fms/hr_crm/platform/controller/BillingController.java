package com.fms.hr_crm.platform.controller;

import com.fms.hr_crm.common.api.platform.TenantBillingApi.InvoiceView;
import com.fms.hr_crm.common.api.platform.TenantBillingApi.PaymentView;
import com.fms.hr_crm.platform.billing.BillingCycle;
import com.fms.hr_crm.platform.billing.BillingDailyRun;
import com.fms.hr_crm.platform.billing.BillingSettingsService;
import com.fms.hr_crm.platform.billing.InvoiceService;
import com.fms.hr_crm.platform.billing.InvoiceStatus;
import com.fms.hr_crm.platform.billing.PaymentService;
import com.fms.hr_crm.platform.billing.PaymentStatus;
import com.fms.hr_crm.platform.billing.PlatformBillingQueries;
import com.fms.hr_crm.platform.billing.SubscriptionStatus;
import com.fms.hr_crm.platform.billing.SubscriptionViews;
import com.fms.hr_crm.platform.billing.dto.BillingRequests;
import com.fms.hr_crm.platform.billing.dto.BillingSettingsDto;
import com.fms.hr_crm.platform.billing.dto.PlatformInvoiceView;
import com.fms.hr_crm.platform.billing.dto.PlatformPaymentView;
import com.fms.hr_crm.platform.billing.dto.PlatformSubscriptionView;
import com.fms.hr_crm.platform.billing.dto.TaxRuleDto;
import com.fms.hr_crm.platform.security.ContextUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Billing for platform staff: payments to verify, invoices, subscriptions, billing settings and tax rules. */
@RestController
@RequestMapping("/api/platform/billing")
@RequiredArgsConstructor
public class BillingController {

    private final PlatformBillingQueries queries;
    private final PaymentService paymentService;
    private final InvoiceService invoiceService;
    private final com.fms.hr_crm.platform.billing.usage.UsageMeteringService usageMetering;
    private final BillingSettingsService settingsService;
    private final BillingDailyRun dailyRun;

    @GetMapping("/payments")
    public List<PlatformPaymentView> payments(@RequestParam(defaultValue = "PENDING_VERIFICATION") PaymentStatus status) {
        return queries.payments(status);
    }

    @PostMapping("/payments/{id}/confirm")
    public PaymentView confirm(@PathVariable UUID id, @AuthenticationPrincipal ContextUser user) {
        return view(paymentService.confirm(id, user.getEmail()));
    }

    @PostMapping("/payments/{id}/reject")
    public PaymentView reject(@PathVariable UUID id, @Valid @RequestBody BillingRequests.Reason body,
                              @AuthenticationPrincipal ContextUser user) {
        return view(paymentService.reject(id, body.reason(), user.getEmail()));
    }

    @PostMapping("/payments/{id}/refund")
    public PaymentView refund(@PathVariable UUID id, @Valid @RequestBody BillingRequests.Reason body,
                              @AuthenticationPrincipal ContextUser user) {
        return view(paymentService.refund(id, body.reason(), user.getEmail()));
    }

    @GetMapping("/invoices")
    public Page<PlatformInvoiceView> invoices(@RequestParam(required = false) InvoiceStatus status,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "50") int size) {
        return queries.invoices(status, page, size);
    }

    @GetMapping("/invoices/{id}/pdf")
    public ResponseEntity<byte[]> pdf(@PathVariable UUID id) {
        var invoice = invoiceService.require(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + invoice.getNumber() + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(invoiceService.pdf(invoice));
    }

    @PostMapping("/tenants/{tenantId}/invoices")
    public InvoiceView issue(@PathVariable UUID tenantId, @Valid @RequestBody BillingRequests.IssueInvoice body,
                             @AuthenticationPrincipal ContextUser user) {
        var cycle = BillingCycle.valueOf(body.billingCycle() == null ? "MONTHLY" : body.billingCycle().toUpperCase(Locale.ROOT));
        return SubscriptionViews.of(invoiceService.forPlan(tenantId, body.plan(), cycle, true, user.getEmail()));
    }

    @PutMapping("/invoices/{id}/discount")
    public InvoiceView discount(@PathVariable UUID id, @Valid @RequestBody BillingRequests.Discount body,
                                @AuthenticationPrincipal ContextUser user) {
        return SubscriptionViews.of(invoiceService.applyDiscount(id, body.amount(), body.reason(), user.getEmail()));
    }

    @PostMapping("/invoices/{id}/void")
    public InvoiceView voidInvoice(@PathVariable UUID id, @Valid @RequestBody BillingRequests.Reason body,
                                   @AuthenticationPrincipal ContextUser user) {
        return SubscriptionViews.of(invoiceService.voidInvoice(id, body.reason(), user.getEmail()));
    }

    @GetMapping("/subscriptions")
    public Page<PlatformSubscriptionView> subscriptions(@RequestParam(required = false) List<SubscriptionStatus> status,
                                                        @RequestParam(defaultValue = "0") int page,
                                                        @RequestParam(defaultValue = "50") int size) {
        return queries.subscriptions(status, page, size);
    }

    @GetMapping("/settings")
    public BillingSettingsDto settings() {
        return BillingSettingsDto.from(settingsService.current());
    }

    @PutMapping("/settings")
    public BillingSettingsDto updateSettings(@Valid @RequestBody BillingSettingsDto body,
                                             @AuthenticationPrincipal ContextUser user) {
        return settingsService.update(body, user.getEmail());
    }

    @GetMapping("/tax-rules")
    public List<TaxRuleDto> taxRules() {
        return settingsService.taxRules();
    }

    @PutMapping("/tax-rules")
    public List<TaxRuleDto> replaceTaxRules(@RequestBody List<@Valid TaxRuleDto> rules,
                                            @AuthenticationPrincipal ContextUser user) {
        return settingsService.replaceTaxRules(rules, user.getEmail());
    }

    /** Runs the daily billing pass now (it also runs on its schedule). */
    @GetMapping("/usage")
    public java.util.List<com.fms.hr_crm.platform.billing.usage.UsageReportRow> usage(
            @org.springframework.web.bind.annotation.RequestParam(required = false)
            @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE)
            java.time.LocalDate date) {
        return usageMetering.report(date);
    }

    @GetMapping("/usage/{tenantId}")
    public java.util.List<com.fms.hr_crm.platform.billing.usage.UsageReportRow> usageHistory(@PathVariable java.util.UUID tenantId) {
        return usageMetering.history(tenantId);
    }

    @PostMapping("/run-daily")
    public BillingDailyRun.Result runDaily() {
        return dailyRun.run();
    }

    private PaymentView view(com.fms.hr_crm.platform.billing.Payment payment) {
        return SubscriptionViews.of(payment, invoiceService.require(payment.getInvoiceId()).getNumber());
    }
}
