package com.fms.hr_crm.tenant.voice.service;

import com.fms.hr_crm.tenant.voice.exception.VoiceResourceNotFoundException;
import com.fms.hr_crm.tenant.voice.model.dto.request.VoiceCostConfigurationRequest;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceCostConfiguration;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceProviderConfig;
import com.fms.hr_crm.tenant.voice.model.enums.BillingRoundingMode;
import com.fms.hr_crm.tenant.voice.repository.VoiceCostConfigurationRepository;
import com.fms.hr_crm.tenant.voice.repository.VoiceProviderConfigRepository;
import com.fms.hr_crm.tenant.voice.service.cost.VoiceCostCalculator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class VoiceCostConfigurationServiceTest {

    private static final UUID TENANT = UUID.randomUUID();
    private static final UUID PROVIDER = UUID.randomUUID();

    private VoiceCostConfigurationRepository repository;
    private VoiceProviderConfigRepository providerRepository;
    private VoiceCostConfigurationService service;

    @BeforeEach
    void setUp() {
        repository = mock(VoiceCostConfigurationRepository.class);
        providerRepository = mock(VoiceProviderConfigRepository.class);
        when(repository.save(any())).thenAnswer(inv -> {
            VoiceCostConfiguration c = inv.getArgument(0);
            if (c.getId() == null) c.setId(UUID.randomUUID());
            return c;
        });
        when(providerRepository.findByIdAndTenantId(PROVIDER, TENANT))
                .thenReturn(Optional.of(VoiceProviderConfig.builder().id(PROVIDER).tenantId(TENANT).build()));
        service = new VoiceCostConfigurationService(repository, providerRepository, new VoiceCostCalculator());
    }

    private static VoiceCostConfigurationRequest request(UUID provider, LocalDate from, LocalDate to) {
        return new VoiceCostConfigurationRequest(provider, from, to, "INR", new BigDecimal("6"), 60,
                new BigDecimal("0.5"), 60, BillingRoundingMode.UP, null, null, null, new BigDecimal("18"));
    }

    private static VoiceCostConfiguration existing(LocalDate from, LocalDate to) {
        return VoiceCostConfiguration.builder().id(UUID.randomUUID()).tenantId(TENANT).providerConfigId(PROVIDER)
                .effectiveFrom(from).effectiveTo(to).currency("INR").aiRatePerMinute(new BigDecimal("6"))
                .telephonyRatePerInterval(new BigDecimal("0.5")).build();
    }

    @Test
    void createsPricingForOwnProvider() {
        var created = service.create(TENANT, request(PROVIDER, LocalDate.of(2026, 1, 1), null));
        assertThat(created.currency()).isEqualTo("INR");
        assertThat(created.minimumBillableSec()).isZero();
        assertThat(created.additionalChargePerCall()).isEqualByComparingTo("0");
    }

    @Test
    void rejectsProviderConfigOfAnotherTenant() {
        assertThatThrownBy(() -> service.create(TENANT, request(UUID.randomUUID(), LocalDate.of(2026, 1, 1), null)))
                .isInstanceOf(VoiceResourceNotFoundException.class);
    }

    @Test
    void rejectsInvertedDateRange() {
        assertThatThrownBy(() -> service.create(TENANT, request(PROVIDER, LocalDate.of(2026, 2, 1), LocalDate.of(2026, 1, 1))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsOverlappingPricingPeriods() {
        when(repository.findAllByTenantIdAndProviderConfigIdOrderByEffectiveFromDesc(TENANT, PROVIDER))
                .thenReturn(List.of(existing(LocalDate.of(2026, 1, 1), null)));
        assertThatThrownBy(() -> service.create(TENANT, request(PROVIDER, LocalDate.of(2026, 6, 1), null)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void allowsAdjacentPeriods() {
        when(repository.findAllByTenantIdAndProviderConfigIdOrderByEffectiveFromDesc(TENANT, PROVIDER))
                .thenReturn(List.of(existing(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 5, 31))));
        assertThat(service.create(TENANT, request(PROVIDER, LocalDate.of(2026, 6, 1), null))).isNotNull();
    }

    @Test
    void updateMayKeepItsOwnPeriod() {
        var row = existing(LocalDate.of(2026, 1, 1), null);
        when(repository.findByIdAndTenantId(row.getId(), TENANT)).thenReturn(Optional.of(row));
        when(repository.findAllByTenantIdAndProviderConfigIdOrderByEffectiveFromDesc(TENANT, PROVIDER)).thenReturn(List.of(row));
        var updated = service.update(TENANT, row.getId(), request(PROVIDER, LocalDate.of(2026, 1, 1), null));
        assertThat(updated.taxPercent()).isEqualByComparingTo("18");
    }

    @Test
    void findsPricingEffectiveOnDate() {
        var old = existing(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 12, 31));
        var current = existing(LocalDate.of(2026, 1, 1), null);
        when(repository.findAllByTenantIdAndProviderConfigIdOrderByEffectiveFromDesc(TENANT, PROVIDER)).thenReturn(List.of(current, old));
        assertThat(service.findEffective(TENANT, PROVIDER, LocalDate.of(2025, 6, 1))).contains(old);
        assertThat(service.findEffective(TENANT, PROVIDER, LocalDate.of(2026, 12, 12))).contains(current);
        assertThat(service.findEffective(TENANT, PROVIDER, LocalDate.of(2024, 1, 1))).isEmpty();
    }

    @Test
    void estimatesUsingStoredRates() {
        var row = existing(LocalDate.of(2026, 1, 1), null);
        when(repository.findByIdAndTenantId(row.getId(), TENANT)).thenReturn(Optional.of(row));
        var estimate = service.estimate(TENANT, row.getId(), 30);
        assertThat(estimate.aiCost()).isEqualByComparingTo("6.00");
        assertThat(estimate.total()).isEqualByComparingTo("6.50");
    }

    @Test
    void listAndDeleteAreTenantScoped() {
        service.list(TENANT, null);
        verify(repository).findAllByTenantIdOrderByEffectiveFromDesc(TENANT);
        var id = UUID.randomUUID();
        when(repository.findByIdAndTenantId(id, TENANT)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.delete(TENANT, id)).isInstanceOf(VoiceResourceNotFoundException.class);
    }
}
