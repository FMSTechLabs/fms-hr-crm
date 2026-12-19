package com.fms.hr_crm.auth.login;

import com.fms.hr_crm.auth.dto.ClientInfo;
import com.fms.hr_crm.auth.entity.LoginEvent;
import com.fms.hr_crm.auth.entity.LoginOutcome;
import com.fms.hr_crm.auth.entity.User;
import com.fms.hr_crm.auth.repository.LoginEventRepository;
import com.fms.hr_crm.auth.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.LockedException;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Login history and temporary lockout. After {@code maxFailures} wrong passwords in a row the account is locked for
 * {@code lockDuration}; a successful sign-in resets the count. Callers' transactions must not roll back on the
 * sign-in exceptions, so failures stay recorded.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class LoginAttemptService {

    private final LoginEventRepository events;
    private final UserRepository users;
    private final LoginProtectionProperties properties;

    /** Refuses sign-in while the account is locked out, before the password is even checked. */
    public void assertNotLockedOut(User user, ClientInfo client) {
        var until = user.getLockedUntil();
        var now = LocalDateTime.now();
        if (until != null && until.isAfter(now)) {
            record(user.getId(), user.getEmail(), LoginOutcome.LOCKED_OUT, client);
            long minutes = Math.max(1, Duration.between(now, until).toMinutes() + 1);
            throw new LockedException("Too many failed sign-in attempts. Try again in " + minutes + " minute"
                    + (minutes == 1 ? "" : "s") + ", or reset your password.");
        }
    }

    /** Counts a wrong password and locks the account when the limit is reached. */
    public void wrongPassword(User user, ClientInfo client) {
        user.setFailedLoginCount(user.getFailedLoginCount() + 1);
        if (user.getFailedLoginCount() >= properties.maxFailures()) {
            user.setLockedUntil(LocalDateTime.now().plus(properties.lockDuration()));
            user.setFailedLoginCount(0);
            log.warn("Account {} locked for {} after {} failed sign-ins", user.getEmail(), properties.lockDuration(),
                    properties.maxFailures());
        }
        users.save(user);
        record(user.getId(), user.getEmail(), LoginOutcome.WRONG_PASSWORD, client);
    }

    /** Clears the failure count after a successful sign-in. */
    public void succeeded(User user, ClientInfo client) {
        user.setFailedLoginCount(0);
        user.setLockedUntil(null);
        record(user.getId(), user.getEmail(), LoginOutcome.SUCCESS, client);
    }

    /** Ends a lockout early (platform support). */
    public void clearLockout(User user) {
        user.setFailedLoginCount(0);
        user.setLockedUntil(null);
    }

    public void record(UUID userId, String email, LoginOutcome outcome, ClientInfo client) {
        var event = new LoginEvent();
        event.setUserId(userId);
        event.setEmail(truncate(email == null ? "" : email.trim().toLowerCase(), 255));
        event.setOutcome(outcome);
        event.setIpAddress(truncate(client.ipAddress(), 64));
        event.setUserAgent(truncate(client.userAgent(), 512));
        events.save(event);
        log.debug("Sign-in attempt for {}: {}", event.getEmail(), outcome);
    }

    /** The latest 20 sign-in attempts on this account, newest first. */
    public List<LoginEvent> history(UUID userId) {
        return events.findTop20ByUserIdOrderByCreatedAtDesc(userId);
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
