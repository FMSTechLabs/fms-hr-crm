package com.fms.hr_crm.platform.repository;

import com.fms.hr_crm.platform.model.entity.TenantProvisioningRun;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface TenantProvisioningRunRepository extends JpaRepository<TenantProvisioningRun, UUID> {

    Optional<TenantProvisioningRun> findByTenantId(UUID tenantId);

    boolean existsByTenantId(UUID tenantId);

    Optional<TenantProvisioningRun> findByRegistrationKey(String registrationKey);
}
