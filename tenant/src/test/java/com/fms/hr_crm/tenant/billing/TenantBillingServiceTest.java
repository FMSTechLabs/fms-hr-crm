package com.fms.hr_crm.tenant.billing;

import com.fms.hr_crm.common.api.platform.TenantBillingApi;
import com.fms.hr_crm.tenant.security.TenantUser;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class TenantBillingServiceTest {

    private final TenantBillingApi api = mock(TenantBillingApi.class);
    private final com.fms.hr_crm.common.api.platform.SubscriptionAccessApi access =
            mock(com.fms.hr_crm.common.api.platform.SubscriptionAccessApi.class);
    private final TenantUsageService usage = mock(TenantUsageService.class);
    private final TenantBillingService service = new TenantBillingService(api, access, usage);
    private final UUID tenant = UUID.randomUUID();

    private TenantUser user(String role) {
        return new TenantUser(UUID.randomUUID(), "u@acme.local", role, tenant, "TENANT", null);
    }

    @Test
    void everyCallUsesTheUsersOwnTenant() {
        var finance = user("FINANCE_USER");
        var invoiceId = UUID.randomUUID();
        service.overview(finance);
        service.invoices(finance);
        service.invoicePdf(finance, invoiceId);
        service.choosePlan(finance, "STARTER", "MONTHLY");
        service.submitPayment(finance, invoiceId, "123456789012", LocalDate.now());
        verify(api).overview(tenant);
        verify(api).invoices(tenant);
        verify(api).invoicePdf(tenant, invoiceId);
        verify(api).choosePlan(tenant, "STARTER", "MONTHLY", "u@acme.local");
        verify(api).submitPayment(tenant, invoiceId, "123456789012", LocalDate.now(), "u@acme.local");
    }

    @Test
    void usageIsMeasuredAgainstThePlan() {
        org.mockito.Mockito.when(usage.usage(tenant)).thenReturn(new com.fms.hr_crm.common.api.tenant.TenantUsage(1, 1, 0, 0, 0, 0, 0));
        org.mockito.Mockito.when(access.access(tenant)).thenReturn(new com.fms.hr_crm.common.api.platform.SubscriptionAccess(
                "ACTIVE", "STARTER", true, null, java.util.Set.of(), com.fms.hr_crm.common.api.platform.PlanLimits.unlimited()));
        org.assertj.core.api.Assertions.assertThat(service.usage(user("FINANCE_USER"))).hasSize(7);
    }

    @Test
    void onlyOwnersCancelOrResume() {
        assertThatThrownBy(() -> service.cancel(user("FINANCE_USER"))).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.resume(user("TENANT_ADMIN"))).isInstanceOf(AccessDeniedException.class);
        service.cancel(user("TENANT_OWNER"));
        service.resume(user("TENANT_OWNER"));
        verify(api).cancel(tenant, "u@acme.local");
        verify(api).resume(tenant, "u@acme.local");
    }
}
