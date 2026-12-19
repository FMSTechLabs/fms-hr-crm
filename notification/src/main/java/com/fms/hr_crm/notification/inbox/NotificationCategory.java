package com.fms.hr_crm.notification.inbox;

/**
 * Kinds of notification a person can switch on or off, with their defaults. Account and security emails (invitations,
 * password resets) are not here: they always go out.
 */
public enum NotificationCategory {
    LEAD_ASSIGNED("A lead is assigned to me", true, false),
    TASK_REMINDER("Task reminders", true, true),
    APPOINTMENT_REMINDER("Appointment reminders", true, true),
    AI_CALL_RESULT("AI call results on my leads", true, false),
    BILLING("Billing and subscription", true, true),
    GENERAL("Other updates", true, false);

    private final String label;
    private final boolean inAppByDefault;
    private final boolean emailByDefault;

    NotificationCategory(String label, boolean inAppByDefault, boolean emailByDefault) {
        this.label = label;
        this.inAppByDefault = inAppByDefault;
        this.emailByDefault = emailByDefault;
    }

    public String label() { return label; }
    public boolean inAppByDefault() { return inAppByDefault; }
    public boolean emailByDefault() { return emailByDefault; }

    /** The category named by an event; unknown names count as GENERAL. */
    public static NotificationCategory of(String name) {
        if (name != null) {
            for (var c : values()) {
                if (c.name().equalsIgnoreCase(name.trim())) {
                    return c;
                }
            }
        }
        return GENERAL;
    }
}
