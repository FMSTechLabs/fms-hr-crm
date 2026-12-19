package com.fms.hr_crm.platform.billing;

import com.fms.hr_crm.platform.model.entity.Tenant;
import com.fms.hr_crm.platform.model.entity.TenantStatus;
import com.fms.hr_crm.platform.repository.TenantRepository;
import com.fms.hr_crm.platform.service.TenantStatusService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.fms.hr_crm.platform.billing.BillingFixtures.CLOCK;
import static com.fms.hr_crm.platform.billing.BillingFixtures.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PaymentServiceTest {

    private final PaymentRepository repository = mock(PaymentRepository.class);
    private final InvoiceRepository invoices = mock(InvoiceRepository.class);
    private final TenantRepository tenants = mock(TenantRepository.class);
    private final SubscriptionLifecycle lifecycle = mock(SubscriptionLifecycle.class);
    private final TenantStatusService tenantStatus = mock(TenantStatusService.class);
    private final BillingNotices notices = mock(BillingNotices.class);
    private final io.micrometer.core.instrument.simple.SimpleMeterRegistry meters = new io.micrometer.core.instrument.simple.SimpleMeterRegistry();
    private final PaymentService service = new PaymentService(repository, invoices, tenants,
            new PaymentGateways(List.of(new ManualUpiPaymentGateway())), lifecycle, tenantStatus,
            mock(InvoicePdfRenderer.class), notices, mock(ApplicationEventPublisher.class), CLOCK, meters);

    private final UUID tenantId = UUID.randomUUID();
    private final Invoice invoice = BillingFixtures.invoice(tenantId, InvoicePurpose.NEW_SUBSCRIPTION);
    private final Tenant tenant = new Tenant();

    @BeforeEach
    void setUp() {
        when(invoices.findByIdAndTenantId(invoice.getId(), tenantId)).thenReturn(Optional.of(invoice));
        when(invoices.findById(invoice.getId())).thenReturn(Optional.of(invoice));
        when(repository.saveAndFlush(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(repository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        tenant.setId(tenantId);
        tenant.setStatus(TenantStatus.TRIAL);
        when(tenants.findById(tenantId)).thenReturn(Optional.of(tenant));
    }

    private Payment pending() {
        var p = new Payment();
        p.setId(UUID.randomUUID());
        p.setInvoiceId(invoice.getId());
        p.setTenantId(tenantId);
        p.setReference("123456789012");
        p.setStatus(PaymentStatus.PENDING_VERIFICATION);
        when(repository.findById(p.getId())).thenReturn(Optional.of(p));
        return p;
    }

    @Test
    void submitStoresTheNormalisedUtrForTheInvoiceAmount() {
        var p = service.submit(tenantId, invoice.getId(), "1234 5678 9012", NOW.toLocalDate(), "o@x");
        assertThat(p.getReference()).isEqualTo("123456789012");
        assertThat(p.getAmount()).isEqualByComparingTo(invoice.getTotal());
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.PENDING_VERIFICATION);
    }

    @Test
    void submitRefusesBadInput() {
        assertThatThrownBy(() -> service.submit(tenantId, invoice.getId(), "12345", NOW.toLocalDate(), "o"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.submit(tenantId, invoice.getId(), "123456789012", NOW.toLocalDate().plusDays(3), "o"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.submit(UUID.randomUUID(), invoice.getId(), "123456789012", NOW.toLocalDate(), "o"))
                .isInstanceOf(IllegalArgumentException.class);
        when(repository.existsByReference("123456789012")).thenReturn(true);
        assertThatThrownBy(() -> service.submit(tenantId, invoice.getId(), "123456789012", NOW.toLocalDate(), "o"))
                .hasMessageContaining("already been submitted");
    }

    @Test
    void submitRefusesARaceOnTheSameUtrAndASecondPendingPayment() {
        when(repository.saveAndFlush(any(Payment.class))).thenThrow(new DataIntegrityViolationException("dup"));
        assertThatThrownBy(() -> service.submit(tenantId, invoice.getId(), "123456789012", NOW.toLocalDate(), "o"))
                .isInstanceOf(IllegalStateException.class);
        when(repository.existsByInvoiceIdAndStatus(invoice.getId(), PaymentStatus.PENDING_VERIFICATION)).thenReturn(true);
        assertThatThrownBy(() -> service.submit(tenantId, invoice.getId(), "123456789013", NOW.toLocalDate(), "o"))
                .hasMessageContaining("being checked");
        invoice.setStatus(InvoiceStatus.PAID);
        assertThatThrownBy(() -> service.submit(tenantId, invoice.getId(), "123456789013", NOW.toLocalDate(), "o"))
                .hasMessageContaining("not waiting");
    }

    @Test
    void confirmPaysTheInvoiceActivatesAndIsIdempotent() {
        var p = pending();
        service.confirm(p.getId(), "staff");
        service.confirm(p.getId(), "staff");
        assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.PAID);
        assertThat(invoice.getPaidAt()).isEqualTo(NOW);
        verify(lifecycle, times(1)).paid(invoice, "staff");
        verify(tenantStatus).activate(tenantId, "staff");
        verify(notices, times(1)).paymentConfirmed(eq(invoice), any());
        org.assertj.core.api.Assertions.assertThat(meters.counter("hrcrm.payments", "event", "confirmed").count()).isEqualTo(1.0);
    }

    @Test
    void rejectNeedsAReasonAndTellsTheCustomer() {
        var p = pending();
        assertThatThrownBy(() -> service.reject(p.getId(), " ", "s")).isInstanceOf(IllegalArgumentException.class);
        service.reject(p.getId(), "Not found", "s");
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.REJECTED);
        verify(notices).paymentRejected(invoice, "123456789012", "Not found");
        assertThatThrownBy(() -> service.confirm(p.getId(), "s")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void refundOnlyConfirmedPayments() {
        var p = pending();
        assertThatThrownBy(() -> service.refund(p.getId(), "r", "s")).isInstanceOf(IllegalStateException.class);
        p.setStatus(PaymentStatus.CONFIRMED);
        service.refund(p.getId(), "Duplicate payment", "s");
        assertThat(p.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.REFUNDED);
        assertThatThrownBy(() -> service.refund(p.getId(), "", "s")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void listsAndMasking() {
        var p = pending();
        when(repository.findByStatusOrderBySubmittedAtAsc(PaymentStatus.PENDING_VERIFICATION)).thenReturn(List.of(p));
        when(repository.findByTenantIdOrderBySubmittedAtDesc(tenantId)).thenReturn(List.of(p));
        when(repository.findByInvoiceIdOrderBySubmittedAtDesc(invoice.getId())).thenReturn(List.of(p));
        assertThat(service.pending()).containsExactly(p);
        assertThat(service.byStatus(PaymentStatus.PENDING_VERIFICATION)).containsExactly(p);
        assertThat(service.forTenant(tenantId)).containsExactly(p);
        assertThat(service.pendingFor(invoice.getId())).contains(p);
        assertThat(PaymentService.masked("123456789012")).isEqualTo("…9012");
    }
}
