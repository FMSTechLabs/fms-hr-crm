package com.fms.hr_crm.tenant.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

import java.time.LocalDateTime;
import java.util.UUID;

/** Which emails an agency wants. One per tenant; missing means the defaults. */
@Entity
@Table(name = "notification_settings")
@Getter
@Setter
@NoArgsConstructor
public class NotificationSettings {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, unique = true)
    private UUID tenantId;

    @Column(name = "lead_assigned", nullable = false)
    private boolean leadAssigned = true;

    @Column(name = "appointment_reminders", nullable = false)
    private boolean appointmentReminders = true;

    @Column(name = "task_due", nullable = false)
    private boolean taskDue = true;

    @Column(name = "daily_summary", nullable = false)
    private boolean dailySummary = false;

    @Column(name = "billing_alerts", nullable = false)
    private boolean billingAlerts = true;

    @Column(name = "billing_email")
    private String billingEmail;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    @Column(name = "updated_by")
    private String updatedBy;
}
