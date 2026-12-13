package com.fms.hr_crm.tenant.voice.model.entity;

import com.fms.hr_crm.tenant.TenantSchema;

import com.fms.hr_crm.tenant.model.entity.BaseEntity;
import com.fms.hr_crm.tenant.voice.model.enums.BillingRoundingMode;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UuidGenerator;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Pricing for one provider configuration over a date range. */
@Entity
@Table(schema = TenantSchema.NAME, name = "voice_cost_configurations")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VoiceCostConfiguration extends BaseEntity {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "provider_config_id", nullable = false)
    private UUID providerConfigId;

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;

    @Column(name = "effective_to")
    private LocalDate effectiveTo;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "ai_rate_per_minute", nullable = false)
    @Builder.Default
    private BigDecimal aiRatePerMinute = BigDecimal.ZERO;

    @Column(name = "ai_billing_interval_sec", nullable = false)
    @Builder.Default
    private int aiBillingIntervalSec = 60;

    @Column(name = "telephony_rate_per_interval", nullable = false)
    @Builder.Default
    private BigDecimal telephonyRatePerInterval = BigDecimal.ZERO;

    @Column(name = "telephony_billing_interval_sec", nullable = false)
    @Builder.Default
    private int telephonyBillingIntervalSec = 60;

    @Enumerated(EnumType.STRING)
    @Column(name = "rounding_mode", nullable = false)
    @Builder.Default
    private BillingRoundingMode roundingMode = BillingRoundingMode.UP;

    @Column(name = "minimum_billable_sec", nullable = false)
    @Builder.Default
    private int minimumBillableSec = 0;

    @Column(name = "number_rental_monthly", nullable = false)
    @Builder.Default
    private BigDecimal numberRentalMonthly = BigDecimal.ZERO;

    @Column(name = "additional_charge_per_call", nullable = false)
    @Builder.Default
    private BigDecimal additionalChargePerCall = BigDecimal.ZERO;

    @Column(name = "tax_percent", nullable = false)
    @Builder.Default
    private BigDecimal taxPercent = BigDecimal.ZERO;
}
