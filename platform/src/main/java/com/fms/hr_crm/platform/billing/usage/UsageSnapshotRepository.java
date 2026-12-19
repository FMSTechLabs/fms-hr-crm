package com.fms.hr_crm.platform.billing.usage;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UsageSnapshotRepository extends JpaRepository<UsageSnapshot, UUID> {

    Optional<UsageSnapshot> findByTenantIdAndSnapshotDate(UUID tenantId, LocalDate date);

    List<UsageSnapshot> findBySnapshotDate(LocalDate date);

    List<UsageSnapshot> findTop90ByTenantIdOrderBySnapshotDateDesc(UUID tenantId);

    Optional<UsageSnapshot> findFirstByOrderBySnapshotDateDesc();
}
