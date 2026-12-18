package com.fms.hr_crm.platform.billing;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    boolean existsByReference(String reference);

    boolean existsByInvoiceIdAndStatus(UUID invoiceId, PaymentStatus status);

    boolean existsByTenantIdAndStatus(UUID tenantId, PaymentStatus status);

    List<Payment> findByStatusOrderBySubmittedAtAsc(PaymentStatus status);

    List<Payment> findByTenantIdOrderBySubmittedAtDesc(UUID tenantId);

    List<Payment> findByInvoiceIdOrderBySubmittedAtDesc(UUID invoiceId);
}
