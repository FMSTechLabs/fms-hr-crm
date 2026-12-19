package com.fms.hr_crm.auth.repository;

import com.fms.hr_crm.auth.entity.TenantMembership;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TenantMembershipRepository extends JpaRepository<TenantMembership, UUID> {

    Optional<TenantMembership> findByUserIdAndTenantId(UUID userId, UUID tenantId);

    List<TenantMembership> findAllByUserId(UUID userId);

    boolean existsByTenantId(UUID tenantId);

    boolean existsByUserIdAndTenantId(UUID userId, UUID tenantId);

    void deleteAllByUserId(UUID userId);
}
