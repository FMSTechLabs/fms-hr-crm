package com.fms.hr_crm.platform.account;

import com.fms.hr_crm.platform.PlatformSchema;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

import java.time.LocalDateTime;
import java.util.UUID;

/** A customer's request to the platform team: support, a data export, or closing their account. */
@Entity
@Table(schema = PlatformSchema.NAME, name = "account_requests")
@Getter
@Setter
@NoArgsConstructor
public class AccountRequest {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AccountRequestType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AccountRequestStatus status = AccountRequestStatus.OPEN;

    @Column(nullable = false, length = 200)
    private String subject;

    @Column(length = 4000)
    private String message;

    @Column(name = "requested_by", nullable = false)
    private String requestedBy;

    @Column(name = "resolution_note", length = 2000)
    private String resolutionNote;

    @Column(name = "handled_by")
    private String handledBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    @PreUpdate
    void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
