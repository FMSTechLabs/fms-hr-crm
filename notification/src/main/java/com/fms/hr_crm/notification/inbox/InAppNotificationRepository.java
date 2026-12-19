package com.fms.hr_crm.notification.inbox;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InAppNotificationRepository extends JpaRepository<InAppNotification, UUID> {

    /** A person's notifications in one organisation (tenantId null: their platform notices). */
    @Query("""
            select n from InAppNotification n where n.userId = :userId
              and ((:tenantId is null and n.tenantId is null) or n.tenantId = :tenantId)
              and (:unreadOnly = false or n.readAt is null)
            order by n.createdAt desc""")
    Page<InAppNotification> findInbox(@Param("userId") UUID userId, @Param("tenantId") UUID tenantId,
                                      @Param("unreadOnly") boolean unreadOnly, Pageable page);

    @Query("""
            select count(n) from InAppNotification n where n.userId = :userId and n.readAt is null
              and ((:tenantId is null and n.tenantId is null) or n.tenantId = :tenantId)""")
    long countUnread(@Param("userId") UUID userId, @Param("tenantId") UUID tenantId);

    @Query("""
            select n from InAppNotification n where n.userId = :userId and n.readAt is null
              and ((:tenantId is null and n.tenantId is null) or n.tenantId = :tenantId)""")
    List<InAppNotification> findUnread(@Param("userId") UUID userId, @Param("tenantId") UUID tenantId);

    Optional<InAppNotification> findByIdAndUserId(UUID id, UUID userId);
}
