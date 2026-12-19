package com.fms.hr_crm.tenant.repository;

import com.fms.hr_crm.tenant.model.entity.Client;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ClientRepository extends JpaRepository<Client, UUID> {
    List<Client> findAllByTenantId(UUID tenantId);
    Optional<Client> findByIdAndTenantId(UUID id, UUID tenantId);
    List<Client> findAllByTenantIdAndAssignedAgentId(UUID tenantId, UUID agentId);
    long countByTenantId(UUID tenantId);
    List<Client> findAllByTenantIdAndLeadId(UUID tenantId, UUID leadId);
}
