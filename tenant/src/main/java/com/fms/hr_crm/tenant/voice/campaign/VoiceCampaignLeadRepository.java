package com.fms.hr_crm.tenant.voice.campaign;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VoiceCampaignLeadRepository extends JpaRepository<VoiceCampaignLead, UUID> {

    List<VoiceCampaignLead> findAllByCampaignIdOrderByCreatedAtAsc(UUID campaignId);

    List<VoiceCampaignLead> findAllByCampaignIdAndStatus(UUID campaignId, CampaignLeadStatus status);

    Optional<VoiceCampaignLead> findByCampaignIdAndLeadId(UUID campaignId, UUID leadId);

    long countByCampaignIdAndStatus(UUID campaignId, CampaignLeadStatus status);

    long countByCampaignIdAndStatusIn(UUID campaignId, List<CampaignLeadStatus> statuses);

    /** Pending leads due for a call, oldest due first. */
    @Query("select l from VoiceCampaignLead l where l.campaignId = :campaignId and l.status = :status "
            + "and (l.nextAttemptAt is null or l.nextAttemptAt <= :now) order by l.nextAttemptAt asc nulls first, l.createdAt asc")
    List<VoiceCampaignLead> findDue(@Param("campaignId") UUID campaignId, @Param("status") CampaignLeadStatus status,
                                    @Param("now") Instant now, Pageable page);
}
