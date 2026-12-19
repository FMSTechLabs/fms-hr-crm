package com.fms.hr_crm.common.event;

import java.util.UUID;

/**
 * Something a person should know about: shown in their in-app inbox and, when their preferences say so, emailed.
 * Published in the transaction of the change; kept only if it commits.
 *
 * @param userId    the person's sign-in id (auth user id)
 * @param tenantId  the organisation it belongs to, null for platform notices
 * @param category  one of the notification module's categories, e.g. LEAD_ASSIGNED
 * @param link      a path in the web app, e.g. /tenant/leads; may be null
 * @param email     where to email it, null for in-app only
 * @param brandName the organisation's name, shown in the email's header
 */
public record UserNotificationEvent(UUID userId, UUID tenantId, String category, String title, String body,
                                    String link, String email, String brandName) {
}
