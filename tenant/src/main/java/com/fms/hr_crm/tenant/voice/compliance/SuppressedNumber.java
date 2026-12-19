package com.fms.hr_crm.tenant.voice.compliance;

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
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.UUID;

/** A phone number the agency must never call with AI. Checked when a call is requested and again before dialling. */
@Entity
@Table(name = "voice_suppression_list")
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SuppressedNumber {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "phone_e164", nullable = false, length = 20)
    private String phoneE164;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SuppressionReason reason;

    @Column(length = 500)
    private String note;

    @Column(name = "source_call_id")
    private UUID sourceCallId;

    @Column(name = "added_by")
    private UUID addedBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
}
