package com.fms.hr_crm.notification.controller;

import com.fms.hr_crm.common.security.VerifiedToken;
import com.fms.hr_crm.notification.inbox.InAppNotification;
import com.fms.hr_crm.notification.inbox.InboxService;
import com.fms.hr_crm.notification.inbox.PreferenceService;
import com.fms.hr_crm.notification.inbox.PreferenceService.Choice;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The signed-in person's in-app notifications and notification settings. */
@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final InboxService inbox;
    private final PreferenceService preferences;

    public record NotificationView(UUID id, String category, String title, String body, String link,
                                   LocalDateTime createdAt, boolean read) {
        static NotificationView of(InAppNotification n) {
            return new NotificationView(n.getId(), n.getCategory().name(), n.getTitle(), n.getBody(), n.getLink(),
                    n.getCreatedAt(), n.getReadAt() != null);
        }
    }

    public record InboxPage(List<NotificationView> content, long totalElements, long unread) {
    }

    public record PreferencesUpdate(@NotNull @Valid List<Choice> choices) {
    }

    @GetMapping
    public InboxPage list(@AuthenticationPrincipal VerifiedToken me,
                          @RequestParam(defaultValue = "false") boolean unreadOnly,
                          @RequestParam(defaultValue = "0") int page,
                          @RequestParam(defaultValue = "30") int size) {
        var result = inbox.inbox(me.userId(), me.tenantId(), unreadOnly, page, size);
        return new InboxPage(result.getContent().stream().map(NotificationView::of).toList(), result.getTotalElements(),
                inbox.unread(me.userId(), me.tenantId()));
    }

    @GetMapping("/unread-count")
    public Map<String, Long> unread(@AuthenticationPrincipal VerifiedToken me) {
        return Map.of("unread", inbox.unread(me.userId(), me.tenantId()));
    }

    @PostMapping("/{id}/read")
    public NotificationView read(@AuthenticationPrincipal VerifiedToken me, @PathVariable UUID id) {
        return NotificationView.of(inbox.markRead(me.userId(), id));
    }

    @PostMapping("/read-all")
    public Map<String, Integer> readAll(@AuthenticationPrincipal VerifiedToken me) {
        return Map.of("marked", inbox.markAllRead(me.userId(), me.tenantId()));
    }

    @GetMapping("/preferences")
    public List<Choice> preferences(@AuthenticationPrincipal VerifiedToken me) {
        return preferences.choices(me.userId());
    }

    @PutMapping("/preferences")
    public List<Choice> updatePreferences(@AuthenticationPrincipal VerifiedToken me,
                                          @Valid @RequestBody PreferencesUpdate update) {
        return preferences.update(me.userId(), update.choices());
    }
}
