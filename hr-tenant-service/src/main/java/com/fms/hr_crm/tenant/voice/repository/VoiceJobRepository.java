package com.fms.hr_crm.tenant.voice.repository;

import com.fms.hr_crm.tenant.voice.model.entity.VoiceJob;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceJobStatus;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceJobType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface VoiceJobRepository extends JpaRepository<VoiceJob, UUID> {

    /** Due pending jobs, plus running jobs whose lock expired (their worker died). */
    @Query("""
            select j.id from VoiceJob j
            where (j.status = com.fms.hr_crm.tenant.voice.model.enums.VoiceJobStatus.PENDING and j.runAt <= :now)
               or (j.status = com.fms.hr_crm.tenant.voice.model.enums.VoiceJobStatus.RUNNING and j.lockedUntil < :now)
            order by j.runAt asc
            """)
    List<UUID> findDueJobIds(@Param("now") Instant now, Pageable pageable);

    /**
     * Claims a job atomically. Only one worker (on any instance) gets 1 back; everyone else gets 0.
     * This conditional update works the same on H2 and PostgreSQL.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Transactional
    @Query("""
            update VoiceJob j set j.status = com.fms.hr_crm.tenant.voice.model.enums.VoiceJobStatus.RUNNING,
                   j.lockedUntil = :lockedUntil, j.attempts = j.attempts + 1
            where j.id = :id
              and ((j.status = com.fms.hr_crm.tenant.voice.model.enums.VoiceJobStatus.PENDING and j.runAt <= :now)
                or (j.status = com.fms.hr_crm.tenant.voice.model.enums.VoiceJobStatus.RUNNING and j.lockedUntil < :now))
            """)
    int claim(@Param("id") UUID id, @Param("now") Instant now, @Param("lockedUntil") Instant lockedUntil);

    List<VoiceJob> findAllByReferenceIdAndJobTypeAndStatusIn(UUID referenceId, VoiceJobType type, List<VoiceJobStatus> statuses);

    long countByStatus(VoiceJobStatus status);
}
