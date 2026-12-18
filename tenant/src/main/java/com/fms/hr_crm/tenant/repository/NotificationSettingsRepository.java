package com.fms.hr_crm.tenant.repository;

import com.fms.hr_crm.tenant.model.entity.NotificationSettings;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface NotificationSettingsRepository extends JpaRepository<NotificationSettings, UUID> {
    Optional<NotificationSettings> findByTenantId(UUID tenantId);
}
