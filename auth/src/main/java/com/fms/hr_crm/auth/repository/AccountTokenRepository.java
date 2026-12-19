package com.fms.hr_crm.auth.repository;

import com.fms.hr_crm.auth.entity.AccountToken;
import com.fms.hr_crm.auth.entity.AccountTokenPurpose;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

public interface AccountTokenRepository extends JpaRepository<AccountToken, UUID> {

    Optional<AccountToken> findByTokenHashAndPurpose(String tokenHash, AccountTokenPurpose purpose);

    long countByUserIdAndPurposeAndCreatedAtAfter(UUID userId, AccountTokenPurpose purpose, LocalDateTime after);

    /** Uses up every open link of this purpose, e.g. older reset links once one has been used. */
    @Modifying
    @Query("update AccountToken t set t.usedAt = :now where t.userId = :userId and t.purpose = :purpose and t.usedAt is null")
    int useAll(UUID userId, AccountTokenPurpose purpose, LocalDateTime now);
}
