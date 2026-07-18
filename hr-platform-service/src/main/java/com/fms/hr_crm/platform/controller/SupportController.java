package com.fms.hr_crm.platform.controller;

import com.fms.hr_crm.common.client.auth.ResetPasswordRequest;
import com.fms.hr_crm.common.client.auth.UnlockUserRequest;
import com.fms.hr_crm.platform.security.ContextUser;
import com.fms.hr_crm.platform.service.SupportService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/platform")
@RequiredArgsConstructor
@Slf4j
public class SupportController {

    private final SupportService supportService;

    /** Platform admin resets a user's password. Forces must-change-password on next login. */
    @PostMapping("/reset-password")
    public ResponseEntity<Void> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request,
            @AuthenticationPrincipal ContextUser currentUser) {
        supportService.resetPassword(request, currentUser.getEmail());
        return ResponseEntity.ok().build();
    }

    /** Platform admin unlocks a suspended or inactive user, restoring ACTIVE status. */
    @PostMapping("/unlock-user")
    public ResponseEntity<Void> unlockUser(
            @Valid @RequestBody UnlockUserRequest request,
            @AuthenticationPrincipal ContextUser currentUser) {
        supportService.unlockUser(request, currentUser.getEmail());
        return ResponseEntity.ok().build();
    }
}
