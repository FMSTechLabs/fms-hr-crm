package com.fms.hr_crm.tenant.repository;

import com.fms.hr_crm.tenant.model.entity.OfficeLocation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OfficeLocationRepository extends JpaRepository<OfficeLocation, UUID> {
    List<OfficeLocation> findAllByTenantId(UUID tenantId);
    Optional<OfficeLocation> findByIdAndTenantId(UUID id, UUID tenantId);
}
