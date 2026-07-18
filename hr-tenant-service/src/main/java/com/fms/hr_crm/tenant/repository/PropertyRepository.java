package com.fms.hr_crm.tenant.repository;

import com.fms.hr_crm.tenant.model.entity.Property;
import com.fms.hr_crm.tenant.model.enums.PropertyCategory;
import com.fms.hr_crm.tenant.model.enums.PropertyStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PropertyRepository extends JpaRepository<Property, UUID> {
    List<Property> findAllByTenantId(UUID tenantId);
    Optional<Property> findByIdAndTenantId(UUID id, UUID tenantId);
    List<Property> findAllByTenantIdAndStatus(UUID tenantId, PropertyStatus status);
    List<Property> findAllByTenantIdAndCategory(UUID tenantId, PropertyCategory category);
    List<Property> findAllByTenantIdAndAssignedAgentId(UUID tenantId, UUID agentId);
    long countByTenantId(UUID tenantId);
}
