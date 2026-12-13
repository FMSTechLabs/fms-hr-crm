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
 * Immutable platform-level audit record. Never deleted — only appended.
 */
@Entity
@Table(schema = PlatformSchema.NAME, name = "audit_logs", indexes = {
        @Index(name = "idx_audit_tenant", columnList = "tenant_id"),
        @Index(name = "idx_audit_actor",  columnList = "actor_email"),
        @Index(name = "idx_audit_created", columnList = "created_at")
})
@Getter
@Setter
@NoArgsConstructor
public class AuditLog {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    /** Null for platform-level actions that are not tenant-scoped. */
    @Column(name = "tenant_id")
    private UUID tenantId;

    /** Email of the platform user who performed the action. */
    @Column(name = "actor_email", nullable = false, length = 255)
    private String actorEmail;

    /** Short action code, e.g. TENANT_CREATED, TENANT_SUSPENDED. */
    @Column(nullable = false, length = 100)
    private String action;

    /** Human-readable detail string for this event. */
    @Column(columnDefinition = "TEXT")
    private String details;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}