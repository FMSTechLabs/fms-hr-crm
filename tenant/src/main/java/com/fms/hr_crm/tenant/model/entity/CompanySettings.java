package com.fms.hr_crm.tenant.model.entity;

import com.fms.hr_crm.tenant.TenantSchema;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UuidGenerator;

import java.util.UUID;

@Entity
@Table(schema = TenantSchema.NAME, name = "company_settings")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CompanySettings extends BaseEntity {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, unique = true)
    private UUID tenantId;

    @Column(name = "company_name")
    private String companyName;

    @Column(name = "logo_url")
    private String logoUrl;

    @Builder.Default
    private String timezone = "UTC";

    @Builder.Default
    private String currency = "USD";

    @Column(name = "lead_sources", columnDefinition = "TEXT")
    private String leadSources;
}
