package com.fms.hr_crm.tenant.voice.repository;

import com.fms.hr_crm.tenant.voice.model.entity.VoiceProviderConfig;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VoiceProviderConfigRepository extends JpaRepository<VoiceProviderConfig, UUID> {

    List<VoiceProviderConfig> findAllByTenantIdOrderByCreatedAtAsc(UUID tenantId);

    Optional<VoiceProviderConfig> findByIdAndTenantId(UUID id, UUID tenantId);

    boolean existsByTenantIdAndNameIgnoreCase(UUID tenantId, String name);

    boolean existsByTenantIdAndNameIgnoreCaseAndIdNot(UUID tenantId, String name, UUID id);

    List<VoiceProviderConfig> findAllByTenantIdAndDefaultConfigTrue(UUID tenantId);
}
