package com.fms.hr_crm.auth.password;

import com.fms.hr_crm.auth.entity.PasswordHistoryEntry;
import com.fms.hr_crm.auth.entity.User;
import com.fms.hr_crm.auth.repository.PasswordHistoryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * The one place a user's password is set: checks the strength rules and the history, stores the hash, and keeps the
 * previous hash in the history. Callers save the user and end sessions as their case needs.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PasswordService {

    private final PasswordPolicy policy;
    private final PasswordEncoder encoder;
    private final PasswordHistoryRepository history;
    private final AccountSecurityProperties properties;

    /**
     * Sets a new password the user chose.
     *
     * @param checkHistory false when the old hash is not a password the user knew (an invitation's random one)
     */
    public void change(User user, String newPassword, boolean checkHistory) {
        policy.validate(newPassword, user.getEmail());
        if (checkHistory) {
            assertNotReused(user, newPassword);
            remember(user);
        }
        user.setPassword(encoder.encode(newPassword));
        user.setPasswordChangedAt(LocalDateTime.now());
        log.debug("Password set for {}", user.getEmail());
    }

    public boolean matches(User user, String rawPassword) {
        return rawPassword != null && encoder.matches(rawPassword, user.getPassword());
    }

    private void assertNotReused(User user, String newPassword) {
        if (matches(user, newPassword)) {
            throw new IllegalArgumentException("Choose a password you have not used recently");
        }
        if (user.getId() == null || properties.passwordHistory() <= 0) {
            return;
        }
        var earlier = history.findByUserIdOrderByCreatedAtDesc(user.getId(), PageRequest.of(0, properties.passwordHistory()));
        if (earlier.stream().anyMatch(entry -> encoder.matches(newPassword, entry.getPasswordHash()))) {
            throw new IllegalArgumentException("Choose a password you have not used recently");
        }
    }

    private void remember(User user) {
        if (user.getId() == null || user.getPassword() == null) {
            return;
        }
        var entry = new PasswordHistoryEntry();
        entry.setUserId(user.getId());
        entry.setPasswordHash(user.getPassword());
        history.save(entry);
    }
}
