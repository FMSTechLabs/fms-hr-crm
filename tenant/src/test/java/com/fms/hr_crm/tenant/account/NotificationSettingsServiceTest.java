package com.fms.hr_crm.tenant.account;

import com.fms.hr_crm.common.event.TenantAuditEvent;
import com.fms.hr_crm.tenant.model.dto.account.NotificationSettingsDto;
import com.fms.hr_crm.tenant.model.entity.NotificationSettings;
import com.fms.hr_crm.tenant.repository.NotificationSettingsRepository;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class NotificationSettingsServiceTest {

    private final NotificationSettingsRepository repository = mock(NotificationSettingsRepository.class);
    private final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
    private final NotificationSettingsService service = new NotificationSettingsService(repository, publisher);
    private final UUID tenant = UUID.randomUUID();

    @Test
    void withoutSavedSettingsTheDefaultsApply() {
        when(repository.findByTenantId(tenant)).thenReturn(Optional.empty());
        var settings = service.get(tenant);
        assertThat(settings.leadAssigned()).isTrue();
        assertThat(settings.dailySummary()).isFalse();
        assertThat(settings.billingAlerts()).isTrue();
        assertThat(settings.billingEmail()).isNull();
    }

    @Test
    void savingStoresEveryChoiceAndIsAudited() {
        when(repository.findByTenantId(tenant)).thenReturn(Optional.of(new NotificationSettings()));
        when(repository.save(any(NotificationSettings.class))).thenAnswer(inv -> inv.getArgument(0));

        var saved = service.update(tenant, new NotificationSettingsDto(false, false, true, true, false, " bills@acme.local "),
                "o@acme.local");

        assertThat(saved).isEqualTo(new NotificationSettingsDto(false, false, true, true, false, "bills@acme.local"));
        verify(publisher).publishEvent(any(TenantAuditEvent.class));
        assertThat(service.update(tenant, new NotificationSettingsDto(true, true, true, true, true, " "), "o")
                .billingEmail()).isNull();
    }
}
