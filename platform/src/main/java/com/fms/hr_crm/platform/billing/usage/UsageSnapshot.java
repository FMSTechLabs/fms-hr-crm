package com.fms.hr_crm.platform.billing.usage;

import com.fms.hr_crm.platform.PlatformSchema;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/** A tenant's usage on one day. AI figures are for the calendar month up to that day. */
@Entity
@Table(schema = PlatformSchema.NAME, name = "usage_snapshots")
@Getter
@Setter
@NoArgsConstructor
public class UsageSnapshot {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "snapshot_date", nullable = false)
    private LocalDate snapshotDate;

    @Column(name = "plan_code", length = 30)
    private String planCode;

    private long users;
    private long recruiters;
    private long viewers;
    private long teams;

    @Column(name = "ai_seconds_month")
    private long aiSecondsMonth;

    @Column(name = "ai_calls_month")
    private long aiCallsMonth;

    @Column(name = "recorded_at", nullable = false)
    private LocalDateTime recordedAt;
}
