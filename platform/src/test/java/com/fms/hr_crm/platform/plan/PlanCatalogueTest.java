package com.fms.hr_crm.platform.plan;

import com.fms.hr_crm.platform.model.entity.Tenant;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PlanCatalogueTest {

    private final Plan retired = TestPlans.plan("OLD", "Old", null, 1, 1, 5, true);
    private final PlanCatalogue catalogue;

    PlanCatalogueTest() {
        retired.setActive(false);
        catalogue = TestPlans.catalogue(retired, TestPlans.starter(), TestPlans.enterprise());
    }

    @Test
    void offeredLeavesOutInactivePlansButAllKeepsThem() {
        assertThat(catalogue.offered()).extracting("code").containsExactly("STARTER", "ENTERPRISE");
        assertThat(catalogue.all()).extracting("code").containsExactly("OLD", "STARTER", "ENTERPRISE");
    }

    @Test
    void findIgnoresCaseAndSpaces() {
        assertThat(catalogue.find(" starter ")).isPresent();
        assertThat(catalogue.find(null)).isEmpty();
        assertThat(catalogue.require("STARTER").getName()).isEqualTo("Starter");
        assertThatThrownBy(() -> catalogue.require("GOLD")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void selfServiceOnlyForActivePlansSoldOnline() {
        assertThat(catalogue.selfService("STARTER")).isPresent();
        assertThat(catalogue.selfService("ENTERPRISE")).isEmpty();
        assertThat(catalogue.selfService("OLD")).isEmpty();
    }

    @Test
    void applyTrialCopiesLimitsAndSetsTheEnd() {
        var tenant = new Tenant();
        var now = LocalDateTime.of(2027, 1, 1, 9, 0);
        catalogue.applyTrial(tenant, TestPlans.starter(), now);
        assertThat(tenant.getPlan()).isEqualTo("STARTER");
        assertThat(tenant.getMaxRecruiters()).isEqualTo(3);
        assertThat(tenant.getMaxViewers()).isEqualTo(2);
        assertThat(tenant.getSubscriptionExpiresAt()).isEqualTo(now.plusDays(14));
    }

    @Test
    void applyLimitsOfAnUnlimitedPlanClearsThem() {
        var tenant = new Tenant();
        tenant.setMaxRecruiters(3);
        catalogue.applyLimits(tenant, TestPlans.enterprise());
        assertThat(tenant.getPlan()).isEqualTo("ENTERPRISE");
        assertThat(tenant.getMaxRecruiters()).isNull();
    }
}
