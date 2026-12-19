package com.fms.hr_crm.auth.controller;

import com.fms.hr_crm.auth.dto.LoginEventResponse;
import com.fms.hr_crm.auth.dto.SessionResponse;
import com.fms.hr_crm.auth.entity.SessionRevokeReason;
import com.fms.hr_crm.auth.login.LoginAttemptService;
import com.fms.hr_crm.auth.security.CurrentSession;
import com.fms.hr_crm.auth.service.SessionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/** The signed-in user's own devices and sign-in history. */
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class SessionController {

    private final SessionService sessionService;
    private final LoginAttemptService loginAttempts;

    @GetMapping("/sessions")
    public List<SessionResponse> sessions(Authentication authentication) {
        var token = CurrentSession.of(authentication);
        return sessionService.listActive(token.userId()).stream()
                .map(session -> SessionResponse.from(session, token.sessionId()))
                .toList();
    }

    /** Signs out one device (404 if it is not the caller's). */
    @DeleteMapping("/sessions/{sessionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@PathVariable UUID sessionId, Authentication authentication) {
        sessionService.revokeOwn(CurrentSession.of(authentication).userId(), sessionId);
    }

    /** Signs out every other device, keeping this one. */
    @PostMapping("/sessions/revoke-others")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeOthers(Authentication authentication) {
        var token = CurrentSession.of(authentication);
        sessionService.revokeOthers(token.userId(), token.sessionId());
    }

    /** Signs out everywhere, this device included. */
    @PostMapping("/logout-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logoutEverywhere(Authentication authentication) {
        sessionService.revokeAll(CurrentSession.of(authentication).userId(), SessionRevokeReason.LOGOUT);
    }

    @GetMapping("/login-history")
    public List<LoginEventResponse> loginHistory(Authentication authentication) {
        return loginAttempts.history(CurrentSession.of(authentication).userId()).stream()
                .map(LoginEventResponse::from)
                .toList();
    }
}
