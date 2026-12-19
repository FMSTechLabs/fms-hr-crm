package com.fms.hr_crm.platform.repository;

import com.fms.hr_crm.platform.model.entity.Tenant;
import com.fms.hr_crm.platform.model.entity.TenantStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Collection;
import java.util.UUID;

public interface TenantRepository extends JpaRepository<Tenant, UUID> {

    boolean existsByName(String name);

    java.util.Optional<Tenant> findByName(String name);

    Page<Tenant> findByStatus(TenantStatus status, Pageable pageable);

    @Query("select t.id from Tenant t")
    List<UUID> findAllIds();

    @Query("select t.id from Tenant t where t.status in :statuses")
    List<UUID> findIdsByStatusIn(@Param("statuses") Collection<TenantStatus> statuses);

    @Query("""
            SELECT t FROM Tenant t
            WHERE (:status IS NULL OR t.status = :status)
              AND (:search IS NULL OR LOWER(t.name) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%')))
            """)
    Page<Tenant> search(
            @Param("status") TenantStatus status,
            @Param("search") String search,
            Pageable pageable
    );

    long countByStatus(TenantStatus status);

    long countByCreatedAtAfter(LocalDateTime after);

    @Query("SELECT COALESCE(SUM(t.userCount), 0) FROM Tenant t")
    long sumUserCount();
}
