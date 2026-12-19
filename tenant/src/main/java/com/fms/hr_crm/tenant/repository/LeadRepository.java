package com.fms.hr_crm.tenant.repository;

import com.fms.hr_crm.tenant.model.entity.Lead;
import com.fms.hr_crm.tenant.model.enums.LeadStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LeadRepository extends JpaRepository<Lead, UUID> {
    List<Lead> findAllByTenantId(UUID tenantId);
    Optional<Lead> findByIdAndTenantId(UUID id, UUID tenantId);
    List<Lead> findAllByTenantIdAndAssignedAgentId(UUID tenantId, UUID agentId);
    List<Lead> findAllByTenantIdAndAssignedAgentIdIn(UUID tenantId, java.util.Collection<UUID> agentIds);
    List<Lead> findAllByTenantIdAndStatus(UUID tenantId, LeadStatus status);
    long countByTenantId(UUID tenantId);
}
