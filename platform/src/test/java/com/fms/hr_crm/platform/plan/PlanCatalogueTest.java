package com.fms.hr_crm.platform.plan;

import com.fms.hr_crm.platform.model.entity.Tenant;
import com.fms.hr_crm.platform.model.entity.TenantPlan;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PlanCatalogueTest {

    static final PlanProperties.Plan STARTER = new PlanProperties.Plan(TenantPlan.STARTER, "Starter", "Small",
            BigDecimal.valueOf(999), "INR", 3, 2, 2048L, true, false, List.of("Leads"));
    static final PlanProperties.Plan ENTERPRISE = new PlanProperties.Plan(TenantPlan.ENTERPRISE, "Enterprise", "Big",
            null, "INR", null, null, null, false, false, null);

    private final PlanCatalogue catalogue = new PlanCatalogue(new PlanProperties(14, List.of(STARTER, ENTERPRISE)));

    @Test
    void listsEveryPlanInOrder() {
        var plans = catalogue.list();
        assertThat(plans).extracting(p -> p.code()).containsExactly("STARTER", "ENTERPRISE");
        assertThat(plans.get(0).monthlyPrice()).isEqualByComparingTo("999");
        assertThat(plans.get(1).monthlyPrice()).isNull();
        assertThat(plans.get(1).features()).isEmpty();
    }

    @Test
    void onlySelfServicePlansCanBeBoughtOnline() {
        assertThat(catalogue.selfService(TenantPlan.STARTER)).contains(STARTER);
        assertThat(catalogue.selfService(TenantPlan.ENTERPRISE)).isEmpty();
        assertThat(catalogue.selfService(TenantPlan.PROFESSIONAL)).isEmpty();
    }

    @Test
    void aTrialGetsThePlansLimitsAndEndsAfterTheTrialDays() {
        var tenant = new Tenant();
        var now = LocalDateTime.of(2026, 12, 19, 10, 0);
        catalogue.applyTrial(tenant, STARTER, now);

        assertThat(tenant.getPlan()).isEqualTo(TenantPlan.STARTER);
        assertThat(tenant.getMaxRecruiters()).isEqualTo(3);
        assertThat(tenant.getMaxViewers()).isEqualTo(2);
        assertThat(tenant.getStorageLimitMb()).isEqualTo(2048L);
        assertThat(tenant.getSubscriptionExpiresAt()).isEqualTo(now.plusDays(14));
        assertThat(catalogue.trialDays()).isEqualTo(14);
    }
}
