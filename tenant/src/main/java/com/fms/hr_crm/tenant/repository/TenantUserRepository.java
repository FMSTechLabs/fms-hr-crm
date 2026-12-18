package com.fms.hr_crm.tenant.repository;

import com.fms.hr_crm.tenant.model.entity.TenantUser;
import com.fms.hr_crm.tenant.model.enums.TenantUserRole;
import com.fms.hr_crm.tenant.model.enums.UserStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TenantUserRepository extends JpaRepository<TenantUser, UUID> {
    List<TenantUser> findAllByTenantId(UUID tenantId);
    /** Everyone but deleted users. */
    List<TenantUser> findAllByTenantIdAndStatusNot(UUID tenantId, UserStatus status);
    List<TenantUser> findAllByTenantIdAndRoleAndStatusNot(UUID tenantId, TenantUserRole role, UserStatus status);
    long countByTenantIdAndRoleAndStatusNot(UUID tenantId, TenantUserRole role, UserStatus status);
    long countByTenantIdAndRoleInAndStatusNot(UUID tenantId, java.util.Collection<TenantUserRole> roles, UserStatus status);
    long countByTenantIdAndRoleInAndStatus(UUID tenantId, java.util.Collection<TenantUserRole> roles, UserStatus status);
    List<TenantUser> findAllByTenantIdAndTeamIdAndStatusNot(UUID tenantId, UUID teamId, UserStatus status);
    boolean existsByCustomRoleId(UUID customRoleId);
    long countByTenantIdAndRoleAndStatus(UUID tenantId, TenantUserRole role, UserStatus status);
    Optional<TenantUser> findByIdAndTenantId(UUID id, UUID tenantId);
    boolean existsByEmailAndTenantId(String email, UUID tenantId);
    List<TenantUser> findAllByTenantIdAndRole(UUID tenantId, TenantUserRole role);
    long countByTenantIdAndRole(UUID tenantId, TenantUserRole role);
    long countByTenantIdAndStatus(UUID tenantId, UserStatus status);
    long countByTenantIdAndStatusNot(UUID tenantId, UserStatus status);
    boolean existsByAuthUserIdAndTenantId(UUID authUserId, UUID tenantId);
    Optional<TenantUser> findByAuthUserIdAndTenantId(UUID authUserId, UUID tenantId);
    List<TenantUser> findAllByTenantIdAndTeamId(UUID tenantId, UUID teamId);
}
