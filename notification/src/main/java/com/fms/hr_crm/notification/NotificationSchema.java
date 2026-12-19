package com.fms.hr_crm.notification;

/** The database schema owned by the notification module (email outbox, in-app notifications). */
public final class NotificationSchema {

    public static final String NAME = "notification";
    public static final String CHANGELOG = "classpath:db/changelog/notification/db.changelog-master.xml";

    private NotificationSchema() {
    }
}
