package com.fms.hr_crm.tenant.voice.repository;

import com.fms.hr_crm.tenant.voice.model.entity.VoiceCallTranscript;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface VoiceCallTranscriptRepository extends JpaRepository<VoiceCallTranscript, UUID> {

    Optional<VoiceCallTranscript> findByCallId(UUID callId);

    /** Transcripts of this tenant's calls that ended before {@code cutoff}. */
    @org.springframework.data.jpa.repository.Query("select t from VoiceCallTranscript t where t.callId in "
            + "(select c.id from VoiceCall c where c.tenantId = :tenantId and c.endedAt < :cutoff)")
    java.util.List<VoiceCallTranscript> findAllEndedBefore(@org.springframework.data.repository.query.Param("tenantId") UUID tenantId,
                                                           @org.springframework.data.repository.query.Param("cutoff") java.time.Instant cutoff);
}
