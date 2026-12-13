package com.fms.hr_crm.tenant.voice.model.entity;

import com.fms.hr_crm.tenant.TenantSchema;

import com.fms.hr_crm.tenant.model.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UuidGenerator;

import java.util.UUID;

/** A call's transcript, stored once per call as JSON segments. Only returned on the call details screen. */
@Entity
@Table(schema = TenantSchema.NAME, name = "voice_call_transcripts")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VoiceCallTranscript extends BaseEntity {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "call_id", nullable = false, unique = true)
    private UUID callId;

    @Column(name = "segments_json", nullable = false, columnDefinition = "TEXT")
    private String segmentsJson;
}
