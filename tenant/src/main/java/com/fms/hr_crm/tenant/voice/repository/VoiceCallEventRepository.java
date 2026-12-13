package com.fms.hr_crm.tenant.voice.repository;

import com.fms.hr_crm.tenant.voice.model.entity.VoiceCallEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface VoiceCallEventRepository extends JpaRepository<VoiceCallEvent, UUID> {

    List<VoiceCallEvent> findAllByCallIdOrderByOccurredAtAscCreatedAtAsc(UUID callId);

    boolean existsByCallIdAndEventType(UUID callId, String eventType);
}
