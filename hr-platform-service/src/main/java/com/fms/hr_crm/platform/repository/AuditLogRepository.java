package com.fms.hr_crm.platform.repository;

import com.fms.hr_crm.platform.model.entity.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface AuditLogRepository extends JpaRepository<AuditLog, UUID> {

    Page<AuditLog> findByTenantId(UUID tenantId, Pageable pageable);

    @Query("""
            SELECT a FROM AuditLog a
            WHERE (:tenantId IS NULL OR a.tenantId = :tenantId)
              AND (:action   IS NULL OR a.action   = :action)
            """)
    Page<AuditLog> search(
            @Param("tenantId") UUID tenantId,
            @Param("action")   String action,
            Pageable pageable
    );
}
