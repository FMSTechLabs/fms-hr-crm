package com.fms.hr_crm.platform.billing;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InvoiceRepository extends JpaRepository<Invoice, UUID> {

    List<Invoice> findByTenantIdOrderByIssuedAtDesc(UUID tenantId);

    Optional<Invoice> findFirstByTenantIdAndStatusOrderByIssuedAtDesc(UUID tenantId, InvoiceStatus status);

    Optional<Invoice> findByIdAndTenantId(UUID id, UUID tenantId);

    Page<Invoice> findAllByOrderByIssuedAtDesc(Pageable pageable);

    Page<Invoice> findByStatusOrderByIssuedAtDesc(InvoiceStatus status, Pageable pageable);
}
