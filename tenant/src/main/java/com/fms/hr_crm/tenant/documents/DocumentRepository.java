package com.fms.hr_crm.tenant.documents;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DocumentRepository extends JpaRepository<Document, UUID> {

    List<Document> findAllByTenantIdAndEntityTypeAndEntityIdOrderByCreatedAtDesc(UUID tenantId, String entityType, UUID entityId);

    Optional<Document> findByIdAndTenantId(UUID id, UUID tenantId);

    @Query("select coalesce(sum(d.sizeBytes), 0) from Document d where d.tenantId = :tenantId")
    long sumSizeBytes(@Param("tenantId") UUID tenantId);
}
