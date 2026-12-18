package com.fms.hr_crm.platform.model.entity;

import com.fms.hr_crm.platform.PlatformSchema;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

import java.time.LocalDateTime;
import java.util.UUID;

/** One completed provisioning step; written in the same transaction as the step's own work where possible. */
@Entity
@Table(schema = PlatformSchema.NAME, name = "tenant_provisioning_steps",
        uniqueConstraints = @UniqueConstraint(name = "uq_provisioning_steps_run_step", columnNames = {"run_id", "step"}))
@Getter
@Setter
@NoArgsConstructor
public class TenantProvisioningStepRecord {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    @Column(name = "run_id", nullable = false)
    private UUID runId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ProvisioningStep step;

    @Column(name = "completed_at", nullable = false)
    private LocalDateTime completedAt = LocalDateTime.now();

    public TenantProvisioningStepRecord(UUID runId, ProvisioningStep step) {
        this.runId = runId;
        this.step = step;
    }
}
