package com.fms.hr_crm.auth.controller;

import com.fms.hr_crm.auth.dto.ChangePasswordRequest;
import com.fms.hr_crm.auth.dto.ForgotPasswordRequest;
import com.fms.hr_crm.auth.dto.ResetPasswordRequest;
import com.fms.hr_crm.auth.dto.TokenRequest;
import com.fms.hr_crm.auth.password.AccountRecoveryService;
import com.fms.hr_crm.auth.password.PasswordChangeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Password change, forgot/reset password and email verification. Link tokens travel in the body only. */
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AccountController {

    private final AccountRecoveryService recoveryService;
    private final PasswordChangeService passwordChangeService;

    /** Always 202, whether or not the address has an account. */
    @PostMapping("/password/forgot")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        recoveryService.requestPasswordReset(request.email());
    }

    @PostMapping("/password/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        recoveryService.resetPassword(request.token(), request.newPassword());
    }

    /** For the signed-in user; ends every session, so they sign in again. */
    @PostMapping("/change-password")
    public void changePassword(@AuthenticationPrincipal String email,
                               @Valid @RequestBody ChangePasswordRequest request) {
        passwordChangeService.change(email, request.currentPassword(), request.newPassword());
    }

    /** Emails the signed-in user a link to verify their address. */
    @PostMapping("/email/verification")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void sendVerification(@AuthenticationPrincipal String email) {
        recoveryService.requestEmailVerification(email);
    }

    @PostMapping("/email/verify")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void verifyEmail(@Valid @RequestBody TokenRequest request) {
        recoveryService.verifyEmail(request.token());
    }
}
