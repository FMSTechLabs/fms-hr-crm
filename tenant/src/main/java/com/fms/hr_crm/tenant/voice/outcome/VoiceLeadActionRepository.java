package com.fms.hr_crm.tenant.voice.outcome;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface VoiceLeadActionRepository extends JpaRepository<VoiceLeadAction, UUID> {

    boolean existsByCallIdAndActionType(UUID callId, String actionType);

    List<VoiceLeadAction> findAllByCallId(UUID callId);
}
