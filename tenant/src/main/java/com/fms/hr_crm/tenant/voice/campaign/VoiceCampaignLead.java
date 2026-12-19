package com.fms.hr_crm.tenant.voice.campaign;

import com.fms.hr_crm.tenant.model.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.UUID;

/** One lead in a campaign, with its attempts. The phone is the one checked when the lead was added. */
@Entity
@Table(name = "voice_campaign_leads")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VoiceCampaignLead extends BaseEntity {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "campaign_id", nullable = false)
    private UUID campaignId;

    @Column(name = "lead_id", nullable = false)
    private UUID leadId;

    @Column(name = "phone_e164", length = 20)
    private String phoneE164;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CampaignLeadStatus status;

    @Column(nullable = false)
    @Builder.Default
    private int attempts = 0;

    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;

    @Column(name = "last_call_id")
    private UUID lastCallId;

    @Column(name = "last_outcome", length = 50)
    private String lastOutcome;

    @Column(name = "skip_reason", length = 300)
    private String skipReason;
}
