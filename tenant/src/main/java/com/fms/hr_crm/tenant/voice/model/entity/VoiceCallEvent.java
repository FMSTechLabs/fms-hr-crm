package com.fms.hr_crm.tenant.voice.model.entity;

import com.fms.hr_crm.tenant.TenantSchema;

import com.fms.hr_crm.tenant.model.entity.BaseEntity;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceCallEventSource;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceCallStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.UUID;

/** One entry in a call's timeline (status change, transcript ready, ...). */
@Entity
@Table(schema = TenantSchema.NAME, name = "voice_call_events")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VoiceCallEvent extends BaseEntity {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "call_id", nullable = false)
    private UUID callId;

    @Column(name = "event_type", nullable = false)
    private String eventType;

    @Enumerated(EnumType.STRING)
    private VoiceCallStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VoiceCallEventSource source;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    private String detail;
}
