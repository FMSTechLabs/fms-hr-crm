package com.fms.hr_crm.platform.plan;

import com.fms.hr_crm.platform.PlatformSchema;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * A plan customers can be on: prices, trial, limits and the features it unlocks. Edited by platform staff. A null
 * price means "priced by agreement"; a null limit means unlimited. Tenants keep their own copy of the limits, so
 * editing a plan never changes what existing customers already have.
 */
@Entity
@Table(schema = PlatformSchema.NAME, name = "plans")
@Getter
@Setter
@NoArgsConstructor
public class Plan {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    @Column(nullable = false, unique = true, length = 30)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 500)
    private String description;

    @Column(name = "monthly_price", precision = 12, scale = 2)
    private BigDecimal monthlyPrice;

    @Column(name = "annual_price", precision = 12, scale = 2)
    private BigDecimal annualPrice;

    @Column(nullable = false, length = 3)
    private String currency = "INR";

    @Column(name = "trial_days", nullable = false)
    private int trialDays = 14;

    @Column(name = "max_users")
    private Integer maxUsers;

    @Column(name = "max_recruiters")
    private Integer maxRecruiters;

    @Column(name = "max_viewers")
    private Integer maxViewers;

    @Column(name = "max_teams")
    private Integer maxTeams;

    @Column(name = "storage_limit_mb")
    private Long storageLimitMb;

    @Column(name = "ai_minutes_per_month")
    private Integer aiMinutesPerMonth;

    @Column(name = "ai_calls_per_month")
    private Integer aiCallsPerMonth;

    @Enumerated(EnumType.STRING)
    @Column(name = "support_level", nullable = false, length = 20)
    private SupportLevel supportLevel = SupportLevel.STANDARD;

    @Column(name = "self_service", nullable = false)
    private boolean selfService = true;

    @Column(nullable = false)
    private boolean highlighted;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(schema = PlatformSchema.NAME, name = "plan_features", joinColumns = @JoinColumn(name = "plan_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "feature", nullable = false, length = 40)
    private Set<PlanFeature> features = EnumSet.noneOf(PlanFeature.class);

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(schema = PlatformSchema.NAME, name = "plan_highlights", joinColumns = @JoinColumn(name = "plan_id"))
    @OrderColumn(name = "position")
    @Column(name = "text", nullable = false, length = 200)
    private List<String> highlights = new ArrayList<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    @Version
    private long version;

    @PreUpdate
    void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
