package com.fms.hr_crm.tenant.model.entity;


import com.fms.hr_crm.tenant.model.enums.LeadStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UuidGenerator;

import java.util.UUID;

@Entity
@Table(name = "leads")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Lead extends BaseEntity {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "first_name", nullable = false)
    private String firstName;

    @Column(name = "last_name")
    private String lastName;

    private String email;

    private String phone;

    private String source;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private LeadStatus status = LeadStatus.NEW;

    @Column(name = "assigned_agent_id")
    private UUID assignedAgentId;

    @Column(columnDefinition = "TEXT")
    private String notes;

    /** HOT, WARM, COLD or NOT_INTERESTED, from the latest AI call that judged it. */
    @Column(name = "interest_level", length = 30)
    private String interestLevel;

    @Column(name = "ai_last_call_at")
    private java.time.Instant aiLastCallAt;

    @Column(name = "ai_call_count", nullable = false)
    @Builder.Default
    private int aiCallCount = 0;

    /** Set when the person opts out or the number is invalid; AI calls are refused while it is set. */
    @Column(name = "do_not_call", nullable = false)
    @Builder.Default
    private boolean doNotCall = false;

    /** AI insight: QUEUED, DONE or FAILED; null until first asked for. */
    @Column(name = "ai_insight_status", length = 20)
    private String aiInsightStatus;

    @Column(name = "ai_insight_requested_at")
    private java.time.Instant aiInsightRequestedAt;

    @Column(name = "ai_score")
    private Integer aiScore;

    @Column(name = "ai_score_label", length = 10)
    private String aiScoreLabel;

    @Column(name = "ai_score_reason", length = 320)
    private String aiScoreReason;

    @Column(name = "ai_next_action", length = 320)
    private String aiNextAction;

    @Column(name = "ai_follow_up_on")
    private java.time.LocalDate aiFollowUpOn;

    @Column(name = "ai_scored_at")
    private java.time.Instant aiScoredAt;
}
