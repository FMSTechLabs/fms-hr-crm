package com.fms.hr_crm.auth.password;

import com.fms.hr_crm.auth.access.SessionAccessCache;
import com.fms.hr_crm.auth.entity.SessionRevokeReason;
import com.fms.hr_crm.auth.entity.User;
import com.fms.hr_crm.auth.repository.UserRepository;
import com.fms.hr_crm.auth.service.SessionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A signed-in user changing their password, and support setting a temporary one. Both end every session. */
@Service
@RequiredArgsConstructor
@Slf4j
public class PasswordChangeService {

    private final UserRepository userRepository;
    private final PasswordService passwordService;
    private final SessionService sessionService;
    private final SessionAccessCache accessCache;
    private final ApplicationEventPublisher events;

    /** Checks the current password, sets the new one and signs the user out everywhere. */
    @Transactional
    public void change(String email, String currentPassword, String newPassword) {
        var user = find(email);
        if (!passwordService.matches(user, currentPassword)) {
            throw new BadCredentialsException("Current password is incorrect");
        }
        passwordService.change(user, newPassword, true);
        user.setMustChangePassword(false);
        userRepository.save(user);
        sessionService.revokeAll(user.getId(), SessionRevokeReason.PASSWORD_CHANGED);
        accessCache.evictUser(user.getId());
        events.publishEvent(AccountEmailEvent.passwordChanged(user.getEmail(), user.getFirstName()));
        log.info("Password changed for {}; all sessions ended", email);
    }

    /** Support sets a temporary password that must be changed at the next sign-in; signs the user out everywhere. */
    @Transactional
    public void adminReset(String email, String newPassword) {
        var user = find(email);
        passwordService.change(user, newPassword, true);
        user.setMustChangePassword(true);
        userRepository.save(user);
        sessionService.revokeAll(user.getId(), SessionRevokeReason.PASSWORD_RESET);
        accessCache.evictUser(user.getId());
        log.info("Admin reset password for {}", email);
    }

    private User find(String email) {
        return userRepository.findByNormalizedEmail(User.normalizeEmail(email))
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
    }
}
