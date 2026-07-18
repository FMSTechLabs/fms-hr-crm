package com.fms.hr_crm.platform.service;

import com.fms.hr_crm.common.client.auth.AuthServiceClient;
import com.fms.hr_crm.common.client.auth.ResetPasswordRequest;
import com.fms.hr_crm.common.client.auth.UnlockUserRequest;
import com.fms.hr_crm.platform.event.PlatformAuditEvent;
import com.fms.hr_crm.platform.model.enums.AuditAction;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

/**
 * Platform support operations — password reset and user unlock.
 * Publishes {@link PlatformAuditEvent} so the audit listener records the action.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SupportService {

    private final AuthServiceClient        authServiceClient;
    private final ApplicationEventPublisher publisher;

    /** Resets a user's password. The user is forced to change it on their next login. */
    public void resetPassword(ResetPasswordRequest request, String actor) {
        log.info("Admin password reset for {} by {}", request.email(), actor);
        authServiceClient.adminResetPassword(request);
        publisher.publishEvent(new PlatformAuditEvent(this, null, actor,
                AuditAction.PASSWORD_RESET,
                "Password reset for " + request.email()));
    }

    /** Unlocks a suspended or inactive account, restoring ACTIVE status. */
    public void unlockUser(UnlockUserRequest request, String actor) {
        log.info("Admin unlock user {} by {}", request.email(), actor);
        authServiceClient.unlockUser(request);
        publisher.publishEvent(new PlatformAuditEvent(this, null, actor,
                AuditAction.USER_UNLOCKED,
                "User unlocked: " + request.email()));
    }
}
