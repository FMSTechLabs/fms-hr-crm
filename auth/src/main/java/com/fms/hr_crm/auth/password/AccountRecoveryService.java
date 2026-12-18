package com.fms.hr_crm.auth.password;

import com.fms.hr_crm.auth.access.SessionAccessCache;
import com.fms.hr_crm.auth.entity.AccountTokenPurpose;
import com.fms.hr_crm.auth.entity.SessionRevokeReason;
import com.fms.hr_crm.auth.entity.User;
import com.fms.hr_crm.auth.entity.UserStatus;
import com.fms.hr_crm.auth.token.LinkUnavailableException;
import com.fms.hr_crm.auth.repository.UserRepository;
import com.fms.hr_crm.auth.service.SessionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Forgot password and email verification (Phase 2.2). Forgot-password never reveals whether an address has an
 * account: the caller always gets the same answer, and only an existing active account gets an email.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AccountRecoveryService {

    private final UserRepository userRepository;
    private final AccountTokenService tokenService;
    private final PasswordService passwordService;
    private final SessionService sessionService;
    private final SessionAccessCache accessCache;
    private final AccountSecurityProperties properties;
    private final ApplicationEventPublisher events;

    /** Emails a reset link if the address belongs to an active account; does nothing visible otherwise. */
    @Transactional
    public void requestPasswordReset(String email) {
        if (email == null || email.isBlank()) {
            return;
        }
        var user = userRepository.findByNormalizedEmail(User.normalizeEmail(email)).orElse(null);
        if (user == null || user.getStatus() != UserStatus.ACTIVE) {
            log.info("Password reset asked for an address without an active account");
            return;
        }
        if (!tokenService.mayIssue(user.getId(), AccountTokenPurpose.PASSWORD_RESET)) {
            log.warn("Password reset for {} not sent: hourly limit reached", user.getEmail());
            return;
        }
        var issued = tokenService.issue(user.getId(), AccountTokenPurpose.PASSWORD_RESET, properties.resetLinkExpiry());
        events.publishEvent(new AccountEmailEvent(AccountEmailEvent.Kind.PASSWORD_RESET, user.getEmail(),
                user.getFirstName(), issued.token(), issued.expiresAt()));
        log.info("Password reset link sent to {}", user.getEmail());
    }

    /** Sets a new password from a reset link and signs the user out everywhere. */
    @Transactional(noRollbackFor = LinkUnavailableException.class)
    public void resetPassword(String token, String newPassword) {
        var userId = tokenService.redeem(token, AccountTokenPurpose.PASSWORD_RESET);
        var user = userRepository.findById(userId)
                .filter(u -> u.getStatus() == UserStatus.ACTIVE)
                .orElseThrow(() -> new LinkUnavailableException("This account cannot be reset. Contact your administrator."));
        passwordService.change(user, newPassword, true);
        user.setMustChangePassword(false);
        user.setEmailVerified(true);          // they opened a link sent to this address
        userRepository.save(user);
        sessionService.revokeAll(user.getId(), SessionRevokeReason.PASSWORD_RESET);
        accessCache.evictUser(user.getId());
        events.publishEvent(AccountEmailEvent.passwordChanged(user.getEmail(), user.getFirstName()));
        log.info("Password of {} reset from an emailed link; all sessions ended", user.getEmail());
    }

    /** Emails a verification link to the signed-in user. */
    @Transactional
    public void requestEmailVerification(String email) {
        var user = userRepository.findByNormalizedEmail(User.normalizeEmail(email))
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        if (user.isEmailVerified()) {
            throw new IllegalStateException("Your email address is already verified");
        }
        if (!tokenService.mayIssue(user.getId(), AccountTokenPurpose.EMAIL_VERIFICATION)) {
            throw new IllegalStateException("Too many verification emails. Please try again in an hour.");
        }
        var issued = tokenService.issue(user.getId(), AccountTokenPurpose.EMAIL_VERIFICATION,
                properties.verifyLinkExpiry());
        events.publishEvent(new AccountEmailEvent(AccountEmailEvent.Kind.EMAIL_VERIFICATION, user.getEmail(),
                user.getFirstName(), issued.token(), issued.expiresAt()));
        log.info("Verification link sent to {}", user.getEmail());
    }

    /** Marks the address verified from a verification link. */
    @Transactional(noRollbackFor = LinkUnavailableException.class)
    public void verifyEmail(String token) {
        var userId = tokenService.redeem(token, AccountTokenPurpose.EMAIL_VERIFICATION);
        userRepository.findById(userId).ifPresent(user -> {
            user.setEmailVerified(true);
            userRepository.save(user);
            log.info("Email address {} verified", user.getEmail());
        });
    }
}
