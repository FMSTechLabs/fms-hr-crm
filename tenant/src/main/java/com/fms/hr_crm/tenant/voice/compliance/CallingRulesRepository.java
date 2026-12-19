package com.fms.hr_crm.tenant.voice.compliance;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface CallingRulesRepository extends JpaRepository<CallingRules, UUID> {

    Optional<CallingRules> findByTenantId(UUID tenantId);
}
