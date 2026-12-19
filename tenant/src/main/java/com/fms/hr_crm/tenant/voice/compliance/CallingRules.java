package com.fms.hr_crm.tenant.voice.compliance;

import com.fms.hr_crm.tenant.model.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

import java.util.UUID;

/**
 * An agency's own calling rules: the hours and days AI calls may be placed (in the agency's time zone), and how many
 * days recordings and transcripts are kept (null keeps them).
 */
@Entity
@Table(name = "voice_calling_rules")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CallingRules extends BaseEntity {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, unique = true)
    private UUID tenantId;

    /** "HH:mm". */
    @Column(name = "window_start", nullable = false, length = 5)
    private String windowStart;

    @Column(name = "window_end", nullable = false, length = 5)
    private String windowEnd;

    /** Comma-separated, e.g. "MON,TUE,WED,THU,FRI,SAT". */
    @Column(name = "calling_days", nullable = false, length = 40)
    private String callingDays;

    @Column(name = "recording_retention_days")
    private Integer recordingRetentionDays;

    @Column(name = "transcript_retention_days")
    private Integer transcriptRetentionDays;
}
