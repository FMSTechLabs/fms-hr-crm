package com.fms.hr_crm.notification.inbox;

import com.fms.hr_crm.common.event.EmailRequestedEvent;
import com.fms.hr_crm.common.event.UserNotificationEvent;
import com.fms.hr_crm.notification.email.MailSenderProperties;
import com.fms.hr_crm.notification.outbox.OutboxClock;
import com.fms.hr_crm.notification.outbox.OutboxService;
import com.fms.hr_crm.notification.template.EmailTemplateRenderer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InboxAndPreferencesTest {

    static final LocalDateTime NOW = LocalDateTime.of(2027, 2, 1, 9, 0);
    private final InAppNotificationRepository notifications = mock(InAppNotificationRepository.class);
    private final NotificationPreferenceRepository prefs = mock(NotificationPreferenceRepository.class);
    private final OutboxClock clock = new OutboxClock(Clock.fixed(NOW.atZone(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault()));
    private final InboxService inbox = new InboxService(notifications, clock);
    private final PreferenceService preferences = new PreferenceService(prefs);
    private final OutboxService outbox = mock(OutboxService.class);
    private final UserNotificationListener listener = new UserNotificationListener(preferences, inbox, outbox,
            new EmailTemplateRenderer(), new MailSenderProperties(false, "no-reply@x", "HR CRM"),
            new NotificationLinks("https://app.example/"));
    private final UUID user = UUID.randomUUID();
    private final UUID tenant = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        when(notifications.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(prefs.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(prefs.findByUserIdAndCategory(any(), any())).thenReturn(Optional.empty());
    }

    private UserNotificationEvent event(String category, String email) {
        return new UserNotificationEvent(user, tenant, category, "New lead: Asha <b>K</b>", "Assigned to you", "/tenant/leads",
                email, "Acme Realty");
    }

    @Test
    void defaultsDecideInAppAndEmail() {
        listener.onUserNotification(event("LEAD_ASSIGNED", "a@x.local")); // in-app yes, email no by default
        verify(notifications).save(any());
        verify(outbox, never()).enqueue(any());

        listener.onUserNotification(event("TASK_REMINDER", "a@x.local")); // both by default
        var email = ArgumentCaptor.forClass(EmailRequestedEvent.class);
        verify(outbox).enqueue(email.capture());
        assertThat(email.getValue().to()).isEqualTo("a@x.local");
        assertThat(email.getValue().htmlBody()).contains("Acme Realty", "https://app.example/tenant/leads")
                .contains("&lt;b&gt;K&lt;/b&gt;").doesNotContain("<b>K</b>");
        assertThat(email.getValue().textBody()).contains("New lead: Asha <b>K</b>", "Open in HR CRM: https://app.example/tenant/leads");
    }

    @Test
    void savedChoicesWinAndBadEventsAreIgnored() {
        var off = new NotificationPreference();
        off.setCategory(NotificationCategory.TASK_REMINDER);
        when(prefs.findByUserIdAndCategory(user, NotificationCategory.TASK_REMINDER)).thenReturn(Optional.of(off));
        listener.onUserNotification(event("TASK_REMINDER", "a@x.local"));
        listener.onUserNotification(new UserNotificationEvent(null, tenant, "X", "t", null, null, null, null));
        listener.onUserNotification(new UserNotificationEvent(user, tenant, "X", " ", null, null, null, null));
        verify(notifications, never()).save(any());
        verify(outbox, never()).enqueue(any());
    }

    @Test
    void preferencesFallBackToDefaultsAndCanBeChanged() {
        when(prefs.findByUserId(user)).thenReturn(List.of());
        var choices = preferences.choices(user);
        assertThat(choices).hasSize(NotificationCategory.values().length);
        assertThat(choices.get(0).email()).isFalse();
        preferences.update(user, List.of(new PreferenceService.Choice(NotificationCategory.LEAD_ASSIGNED, null, true, true)));
        verify(prefs).save(org.mockito.ArgumentMatchers.argThat(p -> p.isEmail() && p.getUserId().equals(user)));
        assertThatThrownBy(() -> preferences.update(user, List.of(new PreferenceService.Choice(null, null, true, true))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(NotificationCategory.of("nope")).isEqualTo(NotificationCategory.GENERAL);
        assertThat(NotificationCategory.of(null)).isEqualTo(NotificationCategory.GENERAL);
    }

    @Test
    void inboxIsPerPersonAndLongTextIsCut() {
        var saved = inbox.add(new UserNotificationEvent(user, tenant, "GENERAL", "x".repeat(300), "y".repeat(2000),
                "https://evil.example", null, null), NotificationCategory.GENERAL);
        assertThat(saved.getTitle()).hasSize(InboxService.TITLE_MAX).endsWith("…");
        assertThat(saved.getBody()).hasSize(InboxService.BODY_MAX);
        assertThat(saved.getLink()).isNull(); // only paths inside the app
        assertThat(InboxService.cut(null, 5)).isNull();

        when(notifications.findByIdAndUserId(saved.getId(), user)).thenReturn(Optional.of(saved));
        assertThat(inbox.markRead(user, saved.getId()).getReadAt()).isEqualTo(NOW);
        assertThatThrownBy(() -> inbox.markRead(UUID.randomUUID(), saved.getId())).isInstanceOf(IllegalArgumentException.class);

        var unread = new InAppNotification();
        when(notifications.findUnread(user, tenant)).thenReturn(List.of(unread));
        assertThat(inbox.markAllRead(user, tenant)).isEqualTo(1);
        assertThat(unread.getReadAt()).isEqualTo(NOW);
        when(notifications.countUnread(user, tenant)).thenReturn(3L);
        assertThat(inbox.unread(user, tenant)).isEqualTo(3);
        when(notifications.findInbox(eq(user), eq(tenant), anyBoolean(), any())).thenReturn(new PageImpl<>(List.of(saved)));
        assertThat(inbox.inbox(user, tenant, false, 0, 500).getContent()).hasSize(1);
    }

    @Test
    void linksNeedAPathAndABaseUrl() {
        assertThat(new NotificationLinks("").absolute("/x")).isNull();
        assertThat(new NotificationLinks("https://a").absolute("x")).isNull();
        assertThat(new NotificationLinks("https://a//").absolute("/x")).isEqualTo("https://a/x");
        assertThat(new EmailTemplateRenderer().render("notification", Map.of("title", "T", "brandName", "B")).text())
                .contains("B", "T").doesNotContain("Open in HR CRM");
    }
}
