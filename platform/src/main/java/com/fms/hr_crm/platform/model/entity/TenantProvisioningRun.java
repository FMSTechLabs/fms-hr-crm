package com.fms.hr_crm.platform.model.entity;

import com.fms.hr_crm.platform.PlatformSchema;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * The provisioning record of one tenant: overall state, the first admin's details (never the password), and the last
 * failure. Completed steps are kept in {@link TenantProvisioningStepRecord}.
 */
@Entity
@Table(schema = PlatformSchema.NAME, name = "tenant_provisioning_runs")
@Getter
@Setter
@NoArgsConstructor
public class TenantProvisioningRun {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, unique = true)
    private UUID tenantId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ProvisioningRunStatus status = ProvisioningRunStatus.IN_PROGRESS;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_status", nullable = false, length = 30)
    private TenantStatus targetStatus;

    @Column(name = "admin_email", nullable = false)
    private String adminEmail;

    @Column(name = "admin_first_name", nullable = false, length = 100)
    private String adminFirstName;

    @Column(name = "admin_last_name", nullable = false, length = 100)
    private String adminLastName;

    /** A platform admin's email, or {@code self-sign-up}. */
    @Column(name = "created_by")
    private String createdBy;

    /** The sign-up page's key for this registration, so a repeated submit finds it. Null for back-office tenants. */
    @Column(name = "registration_key", length = 64, unique = true)
    private String registrationKey;

    /** Starting company settings for the tenant's own schema; null keeps the defaults. */
    @Column(name = "timezone", length = 64)
    private String timezone;

    @Column(name = "currency", length = 3)
    private String currency;

    @Column(name = "admin_user_id")
    private UUID adminUserId;

    @Column(nullable = false)
    private int attempts;

    @Enumerated(EnumType.STRING)
    @Column(name = "failed_step", length = 30)
    private ProvisioningStep failedStep;

    @Column(name = "last_error", length = 500)
    private String lastError;

    @Column(name = "started_at", nullable = false)
    private LocalDateTime startedAt = LocalDateTime.now();

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    /** Stops two retries of the same tenant from running at once. */
    @Version
    private long version;

    @PreUpdate
    void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
