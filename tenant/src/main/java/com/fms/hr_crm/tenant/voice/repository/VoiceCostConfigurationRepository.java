package com.fms.hr_crm.tenant.voice.repository;

import com.fms.hr_crm.tenant.voice.model.entity.VoiceCostConfiguration;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VoiceCostConfigurationRepository extends JpaRepository<VoiceCostConfiguration, UUID> {

    List<VoiceCostConfiguration> findAllByTenantIdOrderByEffectiveFromDesc(UUID tenantId);

    List<VoiceCostConfiguration> findAllByTenantIdAndProviderConfigIdOrderByEffectiveFromDesc(UUID tenantId, UUID providerConfigId);

    Optional<VoiceCostConfiguration> findByIdAndTenantId(UUID id, UUID tenantId);
}
