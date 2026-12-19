package com.fms.hr_crm.notification.inbox;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Each person's choice of in-app and email per category, falling back to the category's defaults. */
@Service
@RequiredArgsConstructor
@Slf4j
public class PreferenceService {

    private final NotificationPreferenceRepository repository;

    public record Choice(NotificationCategory category, String label, boolean inApp, boolean email) {
    }

    @Transactional(readOnly = true)
    public List<Choice> choices(UUID userId) {
        Map<NotificationCategory, NotificationPreference> saved = repository.findByUserId(userId).stream()
                .collect(Collectors.toMap(NotificationPreference::getCategory, Function.identity(), (a, b) -> a));
        return Arrays.stream(NotificationCategory.values()).map(c -> choice(c, saved.get(c))).toList();
    }

    @Transactional(readOnly = true)
    public Choice choice(UUID userId, NotificationCategory category) {
        return choice(category, repository.findByUserIdAndCategory(userId, category).orElse(null));
    }

    /** Saves the given choices; categories not listed keep theirs. */
    @Transactional
    public List<Choice> update(UUID userId, List<Choice> changes) {
        for (var change : changes) {
            if (change.category() == null) {
                throw new IllegalArgumentException("Each choice needs a category");
            }
            var pref = repository.findByUserIdAndCategory(userId, change.category()).orElseGet(() -> {
                var p = new NotificationPreference();
                p.setUserId(userId);
                p.setCategory(change.category());
                return p;
            });
            pref.setInApp(change.inApp());
            pref.setEmail(change.email());
            repository.save(pref);
        }
        log.info("Notification preferences of user {} updated ({} categories)", userId, changes.size());
        return choices(userId);
    }

    private static Choice choice(NotificationCategory c, NotificationPreference saved) {
        return saved == null ? new Choice(c, c.label(), c.inAppByDefault(), c.emailByDefault())
                : new Choice(c, c.label(), saved.isInApp(), saved.isEmail());
    }
}
