package com.fms.hr_crm.platform.billing;

import com.fms.hr_crm.platform.PlatformSchema;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** Billing settings platform staff edit: where customers pay, the grace policy, and the seller on invoices. */
@Entity
@Table(schema = PlatformSchema.NAME, name = "billing_settings")
@Getter
@Setter
@NoArgsConstructor
public class BillingSettings {

    /** There is one row. */
    public static final int ID = 1;

    @Id
    private Integer id = ID;

    @Column(name = "upi_id", length = 100)
    private String upiId;

    @Column(name = "payee_name", length = 100)
    private String payeeName;

    @Column(name = "qr_enabled", nullable = false)
    private boolean qrEnabled = true;

    /** Days of full access after a trial or paid period ends unpaid, before read-only. */
    @Column(name = "grace_days", nullable = false)
    private int graceDays = 7;

    /** Days a subscription stays suspended before it expires. */
    @Column(name = "expire_after_days", nullable = false)
    private int expireAfterDays = 30;

    /** Days before a paid period ends that the renewal invoice is issued. */
    @Column(name = "renewal_notice_days", nullable = false)
    private int renewalNoticeDays = 7;

    /** Days before a trial ends that the customer is reminded. */
    @Column(name = "trial_notice_days", nullable = false)
    private int trialNoticeDays = 3;

    @Column(name = "invoice_prefix", nullable = false, length = 20)
    private String invoicePrefix = "INV";

    @Column(name = "seller_name", length = 200)
    private String sellerName;

    @Column(name = "seller_address", length = 500)
    private String sellerAddress;

    @Column(name = "seller_tax_id", length = 50)
    private String sellerTaxId;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    @Column(name = "updated_by")
    private String updatedBy;

    @Version
    private long version;
}
