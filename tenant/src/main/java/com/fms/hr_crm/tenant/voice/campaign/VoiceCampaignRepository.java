package com.fms.hr_crm.tenant.voice.campaign;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VoiceCampaignRepository extends JpaRepository<VoiceCampaign, UUID> {

    List<VoiceCampaign> findAllByTenantIdOrderByCreatedAtDesc(UUID tenantId);

    List<VoiceCampaign> findAllByTenantIdAndStatus(UUID tenantId, CampaignStatus status);

    Optional<VoiceCampaign> findByIdAndTenantId(UUID id, UUID tenantId);
}
