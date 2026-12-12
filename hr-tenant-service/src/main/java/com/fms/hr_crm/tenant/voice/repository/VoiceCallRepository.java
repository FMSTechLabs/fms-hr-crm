package com.fms.hr_crm.tenant.voice.repository;

import com.fms.hr_crm.tenant.voice.model.entity.VoiceCall;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceCallStatus;
import com.fms.hr_crm.tenant.voice.provider.ProviderType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VoiceCallRepository extends JpaRepository<VoiceCall, UUID>, JpaSpecificationExecutor<VoiceCall> {

    Optional<VoiceCall> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<VoiceCall> findByTenantIdAndIdempotencyKey(UUID tenantId, String idempotencyKey);

    Optional<VoiceCall> findByProviderTypeAndProviderCallId(ProviderType providerType, String providerCallId);

    boolean existsByTenantIdAndLeadIdAndStatusIn(UUID tenantId, UUID leadId, Collection<VoiceCallStatus> statuses);

    boolean existsByTenantIdAndLeadIdAndCreatedAtAfter(UUID tenantId, UUID leadId, java.time.LocalDateTime after);

    long countByProviderConfigIdAndStatusIn(UUID providerConfigId, Collection<VoiceCallStatus> statuses);

    List<VoiceCall> findTop20ByTenantIdAndLeadIdOrderByCreatedAtDesc(UUID tenantId, UUID leadId);

    List<VoiceCall> findAllByStatusInAndQueuedAtBefore(Collection<VoiceCallStatus> statuses, Instant before);
}
