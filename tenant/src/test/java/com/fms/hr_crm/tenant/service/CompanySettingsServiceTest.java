package com.fms.hr_crm.tenant.service;

import com.fms.hr_crm.tenant.model.entity.CompanySettings;
import com.fms.hr_crm.tenant.repository.CompanySettingsRepository;
import com.fms.hr_crm.tenant.repository.OfficeLocationRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CompanySettingsServiceTest {

    private final CompanySettingsRepository settings = mock(CompanySettingsRepository.class);
    private final CompanySettingsService service =
            new CompanySettingsService(settings, mock(OfficeLocationRepository.class),
                    mock(com.fms.hr_crm.tenant.account.TenantAuditRecorder.class));
    private final UUID tenant = UUID.randomUUID();

    @Test
    void defaultsCreateTheSettingsFromTheRegistration() {
        when(settings.findByTenantId(tenant)).thenReturn(Optional.empty());

        service.applyDefaults(tenant, "Acme Homes", "Asia/Kolkata", "INR");

        var saved = ArgumentCaptor.forClass(CompanySettings.class);
        verify(settings).save(saved.capture());
        assertThat(saved.getValue().getCompanyName()).isEqualTo("Acme Homes");
        assertThat(saved.getValue().getTimezone()).isEqualTo("Asia/Kolkata");
        assertThat(saved.getValue().getCurrency()).isEqualTo("INR");
    }

    @Test
    void missingChoicesKeepTheDefaults() {
        when(settings.findByTenantId(tenant)).thenReturn(Optional.empty());

        service.applyDefaults(tenant, "Acme", null, " ");

        var saved = ArgumentCaptor.forClass(CompanySettings.class);
        verify(settings).save(saved.capture());
        assertThat(saved.getValue().getTimezone()).isEqualTo("UTC");
        assertThat(saved.getValue().getCurrency()).isEqualTo("USD");
    }

    @Test
    void existingSettingsAreNeverOverwritten() {
        when(settings.findByTenantId(tenant)).thenReturn(Optional.of(CompanySettings.builder().tenantId(tenant).build()));

        service.applyDefaults(tenant, "Acme", "UTC", "INR");

        verify(settings, never()).save(any());
    }
}
