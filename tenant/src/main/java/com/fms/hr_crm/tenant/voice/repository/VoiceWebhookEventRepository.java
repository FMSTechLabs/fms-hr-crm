package com.fms.hr_crm.tenant.voice.repository;

import com.fms.hr_crm.tenant.voice.model.entity.VoiceWebhookEvent;
import com.fms.hr_crm.tenant.voice.provider.ProviderType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface VoiceWebhookEventRepository extends JpaRepository<VoiceWebhookEvent, UUID> {

    boolean existsByProviderTypeAndDedupKey(ProviderType providerType, String dedupKey);
}
