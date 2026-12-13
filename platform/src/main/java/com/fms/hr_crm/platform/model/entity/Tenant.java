package com.fms.hr_crm.platform.model.entity;

import com.fms.hr_crm.platform.PlatformSchema;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(schema = PlatformSchema.NAME, name = "tenants")
@Getter
@Setter
@NoArgsConstructor
public class Tenant {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    @Column(nullable = false, unique = true)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TenantPlan plan;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private TenantStatus status = TenantStatus.TRIAL;

    /** Email of the first admin user — denormalized for quick display. */
    @Column(name = "admin_email", nullable = false)
    private String adminEmail;

    /** Denormalized user count — incremented when users are added to this tenant. */
    @Column(name = "user_count", nullable = false)
    private int userCount = 0;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    @Column(name = "suspended_at")
    private LocalDateTime suspendedAt;

    // ── License limits (null = use plan default) ──────────────────────────────
    /** Maximum number of RECRUITER users for this tenant. */
    @Column(name = "max_recruiters")
    private Integer maxRecruiters;

    /** Maximum number of VIEWER users for this tenant. */
    @Column(name = "max_viewers")
    private Integer maxViewers;

    /** Storage quota in megabytes. */
    @Column(name = "storage_limit_mb")
    private Long storageLimitMb;

    /** Maximum resume uploads allowed per month. */
    @Column(name = "resume_upload_limit")
    private Integer resumeUploadLimit;

    /** When the current subscription period ends. Null = no expiry (lifetime/manual). */
    @Column(name = "subscription_expires_at")
    private LocalDateTime subscriptionExpiresAt;

    @PreUpdate
    void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
