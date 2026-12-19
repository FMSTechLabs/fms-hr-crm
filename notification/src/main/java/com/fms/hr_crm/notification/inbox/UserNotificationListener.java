package com.fms.hr_crm.notification.inbox;

import com.fms.hr_crm.common.event.EmailRequestedEvent;
import com.fms.hr_crm.common.event.UserNotificationEvent;
import com.fms.hr_crm.notification.email.MailSenderProperties;
import com.fms.hr_crm.notification.outbox.OutboxService;
import com.fms.hr_crm.notification.template.EmailTemplateRenderer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.HashMap;

/**
 * Delivers a {@link UserNotificationEvent} the way the person chose: to the in-app inbox and, when they want it and an
 * address is given, by email from the notification template. Runs in the publisher's transaction.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class UserNotificationListener {

    private final PreferenceService preferences;
    private final InboxService inbox;
    private final OutboxService outbox;
    private final EmailTemplateRenderer templates;
    private final MailSenderProperties mail;
    private final NotificationLinks links;

    @EventListener
    public void onUserNotification(UserNotificationEvent event) {
        if (event.userId() == null || event.title() == null || event.title().isBlank()) {
            log.warn("Notification without a person or title ignored ({})", event.category());
            return;
        }
        var category = NotificationCategory.of(event.category());
        var choice = preferences.choice(event.userId(), category);
        if (choice.inApp()) {
            inbox.add(event, category);
        }
        if (choice.email() && event.email() != null && !event.email().isBlank()) {
            var values = new HashMap<String, Object>();
            values.put("brandName", event.brandName() == null || event.brandName().isBlank()
                    ? (mail.fromName() == null ? "HR CRM" : mail.fromName()) : event.brandName());
            values.put("title", event.title());
            values.put("body", event.body());
            values.put("url", links.absolute(event.link()));
            var rendered = templates.render("notification", values);
            outbox.enqueue(new EmailRequestedEvent(event.email(), InboxService.cut(event.title(), 200),
                    rendered.text(), rendered.html()));
        }
    }
}
