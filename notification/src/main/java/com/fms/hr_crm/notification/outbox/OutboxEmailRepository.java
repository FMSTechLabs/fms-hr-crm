package com.fms.hr_crm.notification.outbox;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface OutboxEmailRepository extends JpaRepository<OutboxEmail, UUID> {

    @Query("select e.id from OutboxEmail e where e.status = :status and e.nextAttemptAt <= :now order by e.nextAttemptAt")
    List<UUID> findDueIds(@Param("status") OutboxStatus status, @Param("now") LocalDateTime now, Pageable page);

    List<OutboxEmail> findByStatusAndClaimedAtBefore(OutboxStatus status, LocalDateTime before);

    Page<OutboxEmail> findAllByOrderByCreatedAtDesc(Pageable page);

    Page<OutboxEmail> findByStatusOrderByCreatedAtDesc(OutboxStatus status, Pageable page);

    long countByStatus(OutboxStatus status);
}
