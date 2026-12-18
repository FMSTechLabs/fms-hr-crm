package com.fms.hr_crm.platform.billing;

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

import java.math.BigDecimal;
import java.util.UUID;

/** Tax added to invoices of customers in a country, e.g. India: GST 18%. */
@Entity
@Table(schema = PlatformSchema.NAME, name = "tax_rules")
@Getter
@Setter
@NoArgsConstructor
public class TaxRule {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    @Column(nullable = false, unique = true, length = 100)
    private String country;

    @Column(name = "tax_name", nullable = false, length = 40)
    private String taxName;

    /** Percent, e.g. 18.00. */
    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal rate;
}
