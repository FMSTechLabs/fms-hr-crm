package com.fms.hr_crm.platform.billing;

import com.fms.hr_crm.platform.PlatformSchema;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** The last invoice number used in a year; invoice numbers run without gaps within a year. */
@Entity
@Table(schema = PlatformSchema.NAME, name = "invoice_counters")
@Getter
@Setter
@NoArgsConstructor
public class InvoiceCounter {

    @Id
    @Column(name = "counter_year")
    private Integer year;

    @Column(name = "last_number", nullable = false)
    private long lastNumber;

    public InvoiceCounter(int year) {
        this.year = year;
    }
}
