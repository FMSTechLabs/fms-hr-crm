package com.fms.hr_crm.tenant.voice.model.entity;

import com.fms.hr_crm.tenant.TenantSchema;

import com.fms.hr_crm.tenant.model.entity.BaseEntity;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceWebhookStatus;
import com.fms.hr_crm.tenant.voice.provider.ProviderType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.UUID;

/**
 * One received provider event. The unique (provider_type, dedup_key) makes redelivered webhooks no-ops.
 * The raw payload is kept only until the event is applied, then cleared.
 */
@Entity
@Table(schema = TenantSchema.NAME, name = "voice_webhook_events")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VoiceWebhookEvent extends BaseEntity {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider_type", nullable = false)
    private ProviderType providerType;

    @Column(name = "provider_config_id", nullable = false)
    private UUID providerConfigId;

    @Column(name = "dedup_key", nullable = false)
    private String dedupKey;

    @Column(name = "provider_call_id")
    private String providerCallId;

    @Column(name = "event_type")
    private String eventType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VoiceWebhookStatus status;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "last_error")
    private String lastError;

    @Column(columnDefinition = "TEXT")
    private String payload;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Column(name = "processed_at")
    private Instant processedAt;
}
