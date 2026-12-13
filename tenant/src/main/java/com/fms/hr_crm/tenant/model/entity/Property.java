package com.fms.hr_crm.tenant.model.entity;

import com.fms.hr_crm.tenant.TenantSchema;

import com.fms.hr_crm.tenant.model.enums.PropertyCategory;
import com.fms.hr_crm.tenant.model.enums.PropertyStatus;
import jakarta.persistence.*;
import org.hibernate.annotations.UuidGenerator;
import lombok.*;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(schema = TenantSchema.NAME, name = "properties")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Property extends BaseEntity {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PropertyCategory category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private PropertyStatus status = PropertyStatus.AVAILABLE;

    @Column(precision = 15, scale = 2)
    private BigDecimal price;

    private String address;

    private String city;

    private Integer bedrooms;

    private Integer bathrooms;

    @Column(name = "area_sq_ft", precision = 10, scale = 2)
    private BigDecimal areaSqFt;

    @Column(name = "owner_id")
    private UUID ownerId;

    @Column(name = "assigned_agent_id")
    private UUID assignedAgentId;
}
