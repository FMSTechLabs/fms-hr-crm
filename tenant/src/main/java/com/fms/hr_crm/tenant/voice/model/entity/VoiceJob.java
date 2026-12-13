package com.fms.hr_crm.tenant.voice.model.entity;

import com.fms.hr_crm.tenant.TenantSchema;

import com.fms.hr_crm.tenant.model.entity.BaseEntity;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceJobStatus;
import com.fms.hr_crm.tenant.voice.model.enums.VoiceJobType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.UUID;

/** A unit of background work, stored in the database so it survives restarts and runs on one instance only. */
@Entity
@Table(schema = TenantSchema.NAME, name = "voice_jobs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VoiceJob extends BaseEntity {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "job_type", nullable = false)
    private VoiceJobType jobType;

    /** The call or webhook event this job works on. */
    @Column(name = "reference_id", nullable = false)
    private UUID referenceId;

    /** Small, non-sensitive extra data (e.g. a sandbox event key). */
    private String payload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VoiceJobStatus status;

    @Column(name = "run_at", nullable = false)
    private Instant runAt;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "max_attempts", nullable = false)
    private int maxAttempts;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "last_error")
    private String lastError;
}
