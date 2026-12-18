package com.fms.hr_crm.platform.api;

import com.fms.hr_crm.platform.account.AccountRequestService;
import com.fms.hr_crm.platform.model.entity.AuditLog;
import com.fms.hr_crm.platform.model.entity.Tenant;
import com.fms.hr_crm.platform.model.entity.TenantPlan;
import com.fms.hr_crm.platform.model.entity.TenantStatus;
import com.fms.hr_crm.platform.plan.PlanCatalogue;
import com.fms.hr_crm.platform.plan.PlanProperties;
import com.fms.hr_crm.platform.repository.AuditLogRepository;
import com.fms.hr_crm.platform.util.TenantHelper;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class TenantAccountApiAdapterTest {

    private final TenantHelper helper = mock(TenantHelper.class);
    private final AccountRequestService requests = mock(AccountRequestService.class);
    private final AuditLogRepository audit = mock(AuditLogRepository.class);
    private final PlanCatalogue plans = new PlanCatalogue(new PlanProperties(14, List.of(new PlanProperties.Plan(
            TenantPlan.STARTER, "Starter", "", BigDecimal.TEN, "INR", 3, 2, 100L, true, false, null))));
    private final TenantAccountApiAdapter adapter = new TenantAccountApiAdapter(helper, plans, requests, audit);
    private final UUID tenantId = UUID.randomUUID();

    @Test
    void subscriptionShowsThePlanAndTheTenantsLimits() {
        var tenant = new Tenant();
        tenant.setPlan(TenantPlan.STARTER);
        tenant.setStatus(TenantStatus.TRIAL);
        tenant.setMaxRecruiters(3);
        tenant.setSubscriptionExpiresAt(LocalDateTime.of(2027, 1, 2, 0, 0));
        when(helper.findOrThrow(tenantId)).thenReturn(tenant);

        var sub = adapter.subscription(tenantId);
        assertThat(sub.planName()).isEqualTo("Starter");
        assertThat(sub.monthlyPrice()).isEqualByComparingTo("10");
        assertThat(sub.status()).isEqualTo("TRIAL");
        assertThat(sub.maxRecruiters()).isEqualTo(3);
        assertThat(sub.expiresAt()).isEqualTo(LocalDateTime.of(2027, 1, 2, 0, 0));

        tenant.setPlan(TenantPlan.ENTERPRISE);
        assertThat(adapter.subscription(tenantId).planName()).isEqualTo("ENTERPRISE");
    }

    @Test
    void requestsGoToTheRequestService() {
        adapter.createRequest(tenantId, "o@x", "SUPPORT", "s", "m");
        adapter.requests(tenantId);
        var id = UUID.randomUUID();
        adapter.withdrawRequest(tenantId, id, "o@x");
        verify(requests).create(tenantId, "o@x", "SUPPORT", "s", "m");
        verify(requests).forTenant(tenantId);
        verify(requests).withdraw(tenantId, id, "o@x");
    }

    @Test
    void auditHistoryIsThisTenantsNewestFirstAndCapped() {
        var entry = new AuditLog();
        entry.setActorEmail("o@x");
        entry.setAction("USER_INVITED");
        entry.setDetails("d");
        when(audit.findByTenantId(eq(tenantId), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(entry)));

        var history = adapter.auditHistory(tenantId, -1, 1000);
        assertThat(history).extracting(e -> e.action()).containsExactly("USER_INVITED");
        verify(audit).findByTenantId(eq(tenantId), argThat((Pageable p) -> p.getPageSize() == 100 && p.getPageNumber() == 0
                && p.getSort().getOrderFor("createdAt").isDescending()));
    }
}
