package com.fms.hr_crm.tenant.voice.compliance;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SuppressedNumberRepository extends JpaRepository<SuppressedNumber, UUID> {

    boolean existsByTenantIdAndPhoneE164(UUID tenantId, String phoneE164);

    Optional<SuppressedNumber> findByTenantIdAndPhoneE164(UUID tenantId, String phoneE164);

    Optional<SuppressedNumber> findByIdAndTenantId(UUID id, UUID tenantId);

    List<SuppressedNumber> findAllByTenantIdOrderByCreatedAtDesc(UUID tenantId);
}
