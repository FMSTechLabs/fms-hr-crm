package com.fms.hr_crm.auth.repository;

import com.fms.hr_crm.auth.entity.SessionRevokeReason;
import com.fms.hr_crm.auth.entity.UserSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface UserSessionRepository extends JpaRepository<UserSession, UUID> {

    List<UserSession> findAllByUserIdAndRevokedAtIsNull(UUID userId);

    List<UserSession> findAllByMembershipIdAndRevokedAtIsNull(UUID membershipId);

    /** Ends every open session of a user; returns how many were ended. */
    @Modifying
    @Query("UPDATE UserSession s SET s.revokedAt = :now, s.revokeReason = :reason "
            + "WHERE s.userId = :userId AND s.revokedAt IS NULL")
    int revokeAllByUserId(UUID userId, SessionRevokeReason reason, LocalDateTime now);
}
