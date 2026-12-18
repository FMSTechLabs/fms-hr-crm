package com.fms.hr_crm.platform.billing;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;

/** Shared objects for billing unit tests. */
final class BillingFixtures {

    static final LocalDateTime NOW = LocalDateTime.of(2027, 3, 10, 12, 0);
    static final BillingClock CLOCK = new BillingClock(Clock.fixed(NOW.atZone(ZoneId.systemDefault()).toInstant(),
            ZoneId.systemDefault()));

    private BillingFixtures() {}

    static Subscription subscription(UUID tenantId, SubscriptionStatus status) {
        var s = new Subscription();
        s.setId(UUID.randomUUID());
        s.setTenantId(tenantId);
        s.setPlanCode("STARTER");
        s.setStatus(status);
        return s;
    }

    static Invoice invoice(UUID tenantId, InvoicePurpose purpose) {
        var i = new Invoice();
        i.setId(UUID.randomUUID());
        i.setTenantId(tenantId);
        i.setNumber("INV-2027-00001");
        i.setPurpose(purpose);
        i.setPlanCode("STARTER");
        i.setPlanName("Starter");
        i.setBillingCycle(BillingCycle.MONTHLY);
        i.setCustomerName("Acme");
        i.setCustomerEmail("owner@acme.local");
        i.setCurrency("INR");
        i.setSubtotal(new BigDecimal("1000.00"));
        i.setTotal(new BigDecimal("1180.00"));
        i.setTaxName("GST");
        i.setTaxRate(new BigDecimal("18.00"));
        i.setTaxAmount(new BigDecimal("180.00"));
        i.setIssuedAt(NOW);
        return i;
    }

    static BillingSettings settings() {
        var s = new BillingSettings();
        s.setUpiId("pay@bank");
        s.setPayeeName("HR CRM");
        return s;
    }
}
