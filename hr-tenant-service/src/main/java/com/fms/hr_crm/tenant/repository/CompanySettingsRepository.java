package com.fms.hr_crm.tenant.repository;

import com.fms.hr_crm.tenant.model.entity.CompanySettings;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface CompanySettingsRepository extends JpaRepository<CompanySettings, UUID> {
    Optional<CompanySettings> findByTenantId(UUID tenantId);
}
