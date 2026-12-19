package com.fms.hr_crm.tenant.voice.model.entity;


import com.fms.hr_crm.tenant.model.entity.BaseEntity;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceCallStatus;
import com.fms.hr_crm.tenant.voice.provider.ProviderType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UuidGenerator;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** One AI call to one lead. Links to the existing Lead by id; lead data itself is never copied here. */
@Entity
@Table(name = "voice_calls")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VoiceCall extends BaseEntity {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "lead_id", nullable = false)
    private UUID leadId;

    @Column(name = "campaign_id")
    private UUID campaignId;

    @Column(name = "provider_config_id", nullable = false)
    private UUID providerConfigId;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider_type", nullable = false)
    private ProviderType providerType;

    @Column(name = "provider_call_id")
    private String providerCallId;

    @Column(name = "phone_e164", nullable = false)
    private String phoneE164;

    @Column(nullable = false)
    @Builder.Default
    private String direction = "OUTBOUND";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VoiceCallStatus status;

    private String outcome;

    private String language;

    @Column(name = "initiated_by_user_id")
    private UUID initiatedByUserId;

    /** The lead's assigned agent when the call was placed, so agents keep seeing their own calls. */
    @Column(name = "lead_agent_id")
    private UUID leadAgentId;

    @Column(name = "idempotency_key")
    private String idempotencyKey;

    @Column(name = "queued_at")
    private Instant queuedAt;

    @Column(name = "dialed_at")
    private Instant dialedAt;

    @Column(name = "answered_at")
    private Instant answeredAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Column(name = "duration_sec")
    private Integer durationSec;

    @Column(name = "billable_sec")
    private Integer billableSec;

    @Column(name = "recording_url")
    private String recordingUrl;

    @Column(columnDefinition = "TEXT")
    private String summary;

    /** What the provider's analysis said (classification, budget, location, ...), as a JSON object. */
    @Column(name = "analysis_json", columnDefinition = "TEXT")
    private String analysisJson;

    @Column(name = "interest_level")
    private String interestLevel;

    @Column(name = "estimated_cost")
    private BigDecimal estimatedCost;

    @Column(name = "provider_cost")
    private BigDecimal providerCost;

    @Column(name = "cost_currency")
    private String costCurrency;

    @Column(name = "error_code")
    private String errorCode;

    @Column(name = "error_detail")
    private String errorDetail;

    @Version
    private long version;
}
