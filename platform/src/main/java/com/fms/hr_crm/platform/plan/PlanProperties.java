package com.fms.hr_crm.platform.plan;

import com.fms.hr_crm.platform.model.entity.TenantPlan;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.math.BigDecimal;
import java.util.List;

/**
 * {@code app.plans.*}: the plans customers can pick, shown on the public pricing page and applied to a tenant that
 * signs up. Configuration until plans become data in Phase 4.
 *
 * @param trialDays length of the free trial a new self-service tenant gets
 * @param catalogue the plans, in the order the pricing page shows them
 */
@ConfigurationProperties(prefix = "app.plans")
public record PlanProperties(
        @DefaultValue("14") int trialDays,
        List<Plan> catalogue) {

    public PlanProperties {
        catalogue = catalogue == null ? List.of() : List.copyOf(catalogue);
    }

    /**
     * @param code           the tenant plan it stands for
     * @param monthlyPrice   null means "contact us"
     * @param maxRecruiters  seats for owners, admins, managers, agents and finance users; null means unlimited
     * @param maxViewers     read-only seats; null means unlimited
     * @param storageLimitMb null means unlimited
     * @param selfService    whether customers can sign up for it themselves (otherwise the page says contact us)
     * @param highlighted    shown as the recommended plan
     */
    public record Plan(
            TenantPlan code,
            String name,
            String description,
            BigDecimal monthlyPrice,
            @DefaultValue("INR") String currency,
            Integer maxRecruiters,
            Integer maxViewers,
            Long storageLimitMb,
            @DefaultValue("true") boolean selfService,
            @DefaultValue("false") boolean highlighted,
            List<String> features) {

        public Plan {
            features = features == null ? List.of() : List.copyOf(features);
        }
    }
}
