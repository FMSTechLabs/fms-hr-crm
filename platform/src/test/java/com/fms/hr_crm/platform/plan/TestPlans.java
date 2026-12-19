package com.fms.hr_crm.platform.plan;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

/** Plans for unit tests, and a catalogue over them. */
public final class TestPlans {

    private TestPlans() {}

    public static Plan starter() {
        return plan("STARTER", "Starter", BigDecimal.TEN, 3, 2, 10, true);
    }

    public static Plan professional() {
        return plan("PROFESSIONAL", "Professional", new BigDecimal("25"), 15, 10, 20, true);
    }

    public static Plan enterprise() {
        return plan("ENTERPRISE", "Enterprise", null, null, null, 30, false);
    }

    public static Plan plan(String code, String name, BigDecimal price, Integer maxRecruiters, Integer maxViewers,
                            int sortOrder, boolean selfService) {
        var p = new Plan();
        p.setCode(code);
        p.setName(name);
        p.setMonthlyPrice(price);
        p.setMaxRecruiters(maxRecruiters);
        p.setMaxViewers(maxViewers);
        p.setStorageLimitMb(maxRecruiters == null ? null : 100L);
        p.setSortOrder(sortOrder);
        p.setSelfService(selfService);
        return p;
    }

    /** A catalogue whose repository holds these plans. */
    public static PlanCatalogue catalogue(Plan... plans) {
        var repository = mock(PlanRepository.class);
        List<Plan> all = Arrays.asList(plans);
        lenient().when(repository.findByCode(anyString())).thenAnswer(inv -> {
            String code = inv.getArgument(0);
            return all.stream().filter(p -> p.getCode().equals(code)).findFirst();
        });
        lenient().when(repository.findAllByOrderBySortOrderAscNameAsc()).thenReturn(all);
        lenient().when(repository.findAllByActiveTrueOrderBySortOrderAscNameAsc())
                .thenAnswer(inv -> all.stream().filter(Plan::isActive).toList());
        return new PlanCatalogue(repository);
    }

}
