package com.fms.hr_crm.platform.repository;

import com.fms.hr_crm.platform.model.entity.TenantProvisioningStepRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TenantProvisioningStepRepository extends JpaRepository<TenantProvisioningStepRecord, UUID> {

    List<TenantProvisioningStepRecord> findAllByRunIdOrderByCompletedAtAsc(UUID runId);
}
