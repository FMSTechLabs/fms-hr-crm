package com.fms.hr_crm.notification.inbox;

import com.fms.hr_crm.common.event.UserNotificationEvent;
import com.fms.hr_crm.notification.outbox.OutboxClock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** A person's in-app inbox. Everyone sees only their own notifications, in the organisation they are signed in to. */
@Service
@RequiredArgsConstructor
@Slf4j
public class InboxService {

    static final int TITLE_MAX = 200;
    static final int BODY_MAX = 1000;

    private final InAppNotificationRepository repository;
    private final OutboxClock clock;

    @Transactional
    public InAppNotification add(UserNotificationEvent event, NotificationCategory category) {
        var n = new InAppNotification();
        n.setUserId(event.userId());
        n.setTenantId(event.tenantId());
        n.setCategory(category);
        n.setTitle(cut(event.title(), TITLE_MAX));
        n.setBody(cut(event.body(), BODY_MAX));
        n.setLink(event.link() != null && event.link().startsWith("/") ? cut(event.link(), 300) : null);
        n.setCreatedAt(clock.now());
        log.debug("In-app notification {} for user {}", category, event.userId());
        return repository.save(n);
    }

    @Transactional(readOnly = true)
    public Page<InAppNotification> inbox(UUID userId, UUID tenantId, boolean unreadOnly, int page, int size) {
        return repository.findInbox(userId, tenantId, unreadOnly,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)));
    }

    @Transactional(readOnly = true)
    public long unread(UUID userId, UUID tenantId) {
        return repository.countUnread(userId, tenantId);
    }

    /** Marks one of the person's own notifications read; another person's is reported as not found. */
    @Transactional
    public InAppNotification markRead(UUID userId, UUID id) {
        var n = repository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new IllegalArgumentException("Notification not found"));
        if (n.getReadAt() == null) {
            n.setReadAt(clock.now());
        }
        return n;
    }

    @Transactional
    public int markAllRead(UUID userId, UUID tenantId) {
        var unread = repository.findUnread(userId, tenantId);
        var now = clock.now();
        unread.forEach(n -> n.setReadAt(now));
        return unread.size();
    }

    static String cut(String value, int max) {
        if (value == null) {
            return null;
        }
        var v = value.strip();
        return v.length() <= max ? v : v.substring(0, max - 1) + "…";
    }
}
