package com.fms.hr_crm.platform.plan;

import com.fms.hr_crm.platform.event.PlatformAuditEvent;
import com.fms.hr_crm.platform.model.dto.PlanRequest;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PlanAdminServiceTest {

    private final PlanRepository repository = mock(PlanRepository.class);
    private final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
    private final PlanAdminService service = new PlanAdminService(repository, publisher);

    private static PlanRequest request(String code, BigDecimal price, boolean selfService, String currency) {
        return new PlanRequest(code, " Gold ", "d", price, null, currency, 30, 50, 20, 10, 5, 1000L, 100, 200,
                SupportLevel.PRIORITY, selfService, false, true, 40, Set.of(PlanFeature.CRM, PlanFeature.AI_CALLING),
                List.of(" Everything ", "More"));
    }

    @Test
    void createSavesEveryFieldAndAudits() {
        when(repository.save(any(Plan.class))).thenAnswer(inv -> inv.getArgument(0));
        var saved = service.create(request("GOLD", new BigDecimal("4999"), true, "inr"), "boss@x");
        assertThat(saved.code()).isEqualTo("GOLD");
        assertThat(saved.name()).isEqualTo("Gold");
        assertThat(saved.currency()).isEqualTo("INR");
        assertThat(saved.trialDays()).isEqualTo(30);
        assertThat(saved.maxTeams()).isEqualTo(5);
        assertThat(saved.featureFlags()).containsExactly("AI_CALLING", "CRM");
        assertThat(saved.features()).containsExactly("Everything", "More");
        verify(publisher).publishEvent(any(PlatformAuditEvent.class));
    }

    @Test
    void createRefusesATakenCodeAnUnknownCurrencyOrAnOnlinePlanWithoutPrice() {
        when(repository.existsByCode("GOLD")).thenReturn(true);
        assertThatThrownBy(() -> service.create(request("GOLD", BigDecimal.ONE, true, "INR"), "a"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.create(request("NEW", BigDecimal.ONE, true, "XXQ"), "a"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.create(request("NEW", null, true, "INR"), "a"))
                .hasMessageContaining("monthly price");
        verify(repository, never()).save(any());
    }

    @Test
    void updateKeepsTheCode() {
        var plan = TestPlans.starter();
        var id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.of(plan));
        when(repository.save(plan)).thenReturn(plan);
        assertThatThrownBy(() -> service.update(id, request("GOLD", BigDecimal.ONE, true, "INR"), "a"))
                .isInstanceOf(IllegalArgumentException.class);

        var updated = service.update(id, request("STARTER", null, false, "USD"), "a");
        assertThat(updated.monthlyPrice()).isNull();
        assertThat(updated.currency()).isEqualTo("USD");
        assertThat(updated.selfService()).isFalse();
    }

    @Test
    void updateOfAMissingPlanIsRefused() {
        assertThatThrownBy(() -> service.update(UUID.randomUUID(), request("X1", BigDecimal.ONE, true, "INR"), "a"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
