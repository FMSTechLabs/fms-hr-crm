package com.fms.hr_crm.tenant.voice.service;

import com.fms.hr_crm.tenant.voice.exception.VoiceResourceNotFoundException;
import com.fms.hr_crm.tenant.voice.model.dto.request.VoiceCostConfigurationRequest;
import com.fms.hr_crm.tenant.voice.model.dto.response.VoiceCostConfigurationResponse;
import com.fms.hr_crm.tenant.voice.model.entity.VoiceCostConfiguration;
import com.fms.hr_crm.tenant.voice.repository.VoiceCostConfigurationRepository;
import com.fms.hr_crm.tenant.voice.repository.VoiceProviderConfigRepository;
import com.fms.hr_crm.tenant.voice.service.cost.CostBreakdown;
import com.fms.hr_crm.tenant.voice.service.cost.CostRates;
import com.fms.hr_crm.tenant.voice.service.cost.VoiceCostCalculator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Provider pricing per tenant, versioned by effective dates that may not overlap. */
@Service
@RequiredArgsConstructor
@Slf4j
public class VoiceCostConfigurationService {

    private final VoiceCostConfigurationRepository repository;
    private final VoiceProviderConfigRepository providerConfigRepository;
    private final VoiceCostCalculator calculator;

    public List<VoiceCostConfigurationResponse> list(UUID tenantId, UUID providerConfigId) {
        var rows = providerConfigId == null
                ? repository.findAllByTenantIdOrderByEffectiveFromDesc(tenantId)
                : repository.findAllByTenantIdAndProviderConfigIdOrderByEffectiveFromDesc(tenantId, providerConfigId);
        return rows.stream().map(VoiceCostConfigurationResponse::from).toList();
    }

    public VoiceCostConfigurationResponse get(UUID tenantId, UUID id) {
        return VoiceCostConfigurationResponse.from(findOrThrow(tenantId, id));
    }

    @Transactional
    public VoiceCostConfigurationResponse create(UUID tenantId, VoiceCostConfigurationRequest request) {
        var entity = VoiceCostConfiguration.builder().tenantId(tenantId).build();
        apply(entity, request);
        validate(tenantId, entity, null);
        var saved = repository.save(entity);
        log.info("Created voice cost configuration {} for provider config {} (tenant {})", saved.getId(), saved.getProviderConfigId(), tenantId);
        return VoiceCostConfigurationResponse.from(saved);
    }

    @Transactional
    public VoiceCostConfigurationResponse update(UUID tenantId, UUID id, VoiceCostConfigurationRequest request) {
        var entity = findOrThrow(tenantId, id);
        apply(entity, request);
        validate(tenantId, entity, id);
        log.info("Updated voice cost configuration {} (tenant {})", id, tenantId);
        return VoiceCostConfigurationResponse.from(repository.save(entity));
    }

    @Transactional
    public void delete(UUID tenantId, UUID id) {
        repository.delete(findOrThrow(tenantId, id));
        log.info("Deleted voice cost configuration {} (tenant {})", id, tenantId);
    }

    public CostBreakdown estimate(UUID tenantId, UUID costConfigurationId, int durationSeconds) {
        return calculator.estimate(CostRates.from(findOrThrow(tenantId, costConfigurationId)), durationSeconds);
    }

    /** The pricing in force for a provider configuration on a given date, if any. */
    public Optional<VoiceCostConfiguration> findEffective(UUID tenantId, UUID providerConfigId, LocalDate date) {
        return repository.findAllByTenantIdAndProviderConfigIdOrderByEffectiveFromDesc(tenantId, providerConfigId).stream()
                .filter(c -> !c.getEffectiveFrom().isAfter(date))
                .filter(c -> c.getEffectiveTo() == null || !c.getEffectiveTo().isBefore(date))
                .findFirst();
    }

    private void apply(VoiceCostConfiguration e, VoiceCostConfigurationRequest r) {
        e.setProviderConfigId(r.providerConfigId());
        e.setEffectiveFrom(r.effectiveFrom());
        e.setEffectiveTo(r.effectiveTo());
        e.setCurrency(r.currency());
        e.setAiRatePerMinute(r.aiRatePerMinute());
        e.setAiBillingIntervalSec(r.aiBillingIntervalSec());
        e.setTelephonyRatePerInterval(r.telephonyRatePerInterval());
        e.setTelephonyBillingIntervalSec(r.telephonyBillingIntervalSec());
        e.setRoundingMode(r.roundingMode());
        e.setMinimumBillableSec(r.minimumBillableSec() == null ? 0 : r.minimumBillableSec());
        e.setNumberRentalMonthly(orZero(r.numberRentalMonthly()));
        e.setAdditionalChargePerCall(orZero(r.additionalChargePerCall()));
        e.setTaxPercent(orZero(r.taxPercent()));
    }

    private void validate(UUID tenantId, VoiceCostConfiguration e, UUID selfId) {
        if (providerConfigRepository.findByIdAndTenantId(e.getProviderConfigId(), tenantId).isEmpty()) {
            throw new VoiceResourceNotFoundException("Voice provider configuration", e.getProviderConfigId());
        }
        if (e.getEffectiveTo() != null && e.getEffectiveTo().isBefore(e.getEffectiveFrom())) {
            throw new IllegalArgumentException("effectiveTo must not be before effectiveFrom");
        }
        boolean overlaps = repository.findAllByTenantIdAndProviderConfigIdOrderByEffectiveFromDesc(tenantId, e.getProviderConfigId())
                .stream()
                .filter(other -> !other.getId().equals(selfId))
                .anyMatch(other -> overlaps(e, other));
        if (overlaps) {
            throw new IllegalStateException("Another pricing entry for this provider covers part of the same dates");
        }
    }

    private static boolean overlaps(VoiceCostConfiguration a, VoiceCostConfiguration b) {
        var aEnd = a.getEffectiveTo() == null ? LocalDate.MAX : a.getEffectiveTo();
        var bEnd = b.getEffectiveTo() == null ? LocalDate.MAX : b.getEffectiveTo();
        return !a.getEffectiveFrom().isAfter(bEnd) && !b.getEffectiveFrom().isAfter(aEnd);
    }

    private VoiceCostConfiguration findOrThrow(UUID tenantId, UUID id) {
        return repository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new VoiceResourceNotFoundException("Voice cost configuration", id));
    }

    private static BigDecimal orZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
