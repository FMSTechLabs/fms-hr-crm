package com.fms.hr_crm.auth.repository;

import com.fms.hr_crm.auth.entity.InvitationStatus;
import com.fms.hr_crm.auth.entity.UserInvitation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserInvitationRepository extends JpaRepository<UserInvitation, UUID> {

    Optional<UserInvitation> findByTokenHash(String tokenHash);

    Optional<UserInvitation> findFirstByUserIdAndStatus(UUID userId, InvitationStatus status);

    Optional<UserInvitation> findFirstByUserIdAndTenantIdAndStatus(UUID userId, UUID tenantId, InvitationStatus status);
}
