package com.fms.hr_crm.tenant.repository;

import com.fms.hr_crm.tenant.model.entity.Deal;
import com.fms.hr_crm.tenant.model.enums.DealStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DealRepository extends JpaRepository<Deal, UUID> {
    List<Deal> findAllByTenantId(UUID tenantId);
    Optional<Deal> findByIdAndTenantId(UUID id, UUID tenantId);
    List<Deal> findAllByTenantIdAndAgentId(UUID tenantId, UUID agentId);
    List<Deal> findAllByTenantIdAndStatus(UUID tenantId, DealStatus status);
    List<Deal> findAllByTenantIdAndClientId(UUID tenantId, UUID clientId);
    List<Deal> findAllByTenantIdAndPropertyId(UUID tenantId, UUID propertyId);
    long countByTenantIdAndStatus(UUID tenantId, DealStatus status);
}
