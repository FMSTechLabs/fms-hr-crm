package com.fms.hr_crm.tenant.voice.repository;

import com.fms.hr_crm.tenant.voice.model.entity.VoiceCallTranscript;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface VoiceCallTranscriptRepository extends JpaRepository<VoiceCallTranscript, UUID> {

    Optional<VoiceCallTranscript> findByCallId(UUID callId);
}
