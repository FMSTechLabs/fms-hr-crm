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

    /** Code of the tenant's {@code Plan}. */
    @Column(nullable = false, length = 30)
    private String plan;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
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

    /** How the tenant was created: by platform staff, or by its customer on the public sign-up page. */
    @Enumerated(EnumType.STRING)
    @Column(name = "signup_source", nullable = false, length = 20)
    private SignupSource signupSource = SignupSource.PLATFORM;

    @Column(name = "country", length = 60)
    private String country;

    @Column(name = "contact_phone", length = 30)
    private String contactPhone;

    /** When the customer accepted the terms and privacy policy at sign-up. */
    @Column(name = "terms_accepted_at")
    private LocalDateTime termsAcceptedAt;

    @PreUpdate
    void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
