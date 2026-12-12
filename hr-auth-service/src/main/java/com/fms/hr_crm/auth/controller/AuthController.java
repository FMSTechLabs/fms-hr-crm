package com.fms.hr_crm.auth.controller;

import com.fms.hr_crm.auth.dto.LoginRequest;
import com.fms.hr_crm.auth.dto.LoginResponse;
import com.fms.hr_crm.auth.dto.RegisterRequest;
import com.fms.hr_crm.auth.dto.RegisterResponse;
import com.fms.hr_crm.auth.dto.TokenValidationResponse;
import com.fms.hr_crm.auth.service.AuthService;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/auth")
@Slf4j
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /** Login with username + password, returns JWT access token and refresh token. */
    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    /**
     * Register a new user. Requires PLATFORM_ADMIN or TENANT_ADMIN; a tenant admin may only
     * create tenant users inside their own tenant.
     */
    @PostMapping("/register")
    public ResponseEntity<RegisterResponse> register(@Valid @RequestBody RegisterRequest request,
                                                     @AuthenticationPrincipal String callerEmail) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request, callerEmail));
    }

    /** Exchange a valid refresh token for a new access + refresh token pair. */
    @PostMapping("/refresh")
    public ResponseEntity<LoginResponse> refresh(@RequestBody Map<String, String> body) {
        return ResponseEntity.ok(authService.refresh(body.get("refreshToken")));
    }

    /** Revoke the refresh token, effectively logging the user out. */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestBody Map<String, String> body) {
        authService.logout(body.get("refreshToken"));
        return ResponseEntity.ok().build();
    }

    /**
     * Validate a JWT access token. Used by other services for inter-service auth checks.
     * Returns validation result with username, userId, and role if valid.
     */
    @GetMapping("/validate")
    public ResponseEntity<TokenValidationResponse> validate(@RequestParam String token) {
        return ResponseEntity.ok(authService.validateToken(token));
    }

    /** Change password for the currently authenticated user. */
    @PostMapping("/change-password")
    public ResponseEntity<Void> changePassword(
            @AuthenticationPrincipal String username,
            @RequestBody Map<String, String> body) {
        authService.changePassword(username, body.get("currentPassword"), body.get("newPassword"));
        return ResponseEntity.ok().build();
    }

    /**
     * Platform admin resets any user's password.
     * Called by hr-platform-service via Feign; not exposed to tenants.
     */
    @PostMapping("/admin/reset-password")
    public ResponseEntity<Void> adminResetPassword(@RequestBody Map<String, String> body) {
        authService.adminResetPassword(body.get("email"), body.get("newPassword"));
        return ResponseEntity.ok().build();
    }

    /**
     * Platform admin unlocks a suspended or inactive user.
     * Called by hr-platform-service via Feign; not exposed to tenants.
     */
    @PostMapping("/admin/unlock-user")
    public ResponseEntity<Void> unlockUser(@RequestBody Map<String, String> body) {
        authService.unlockUser(body.get("email"));
        return ResponseEntity.ok().build();
    }
}
