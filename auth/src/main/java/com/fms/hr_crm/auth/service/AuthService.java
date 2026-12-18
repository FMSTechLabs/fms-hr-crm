package com.fms.hr_crm.auth.service;

import com.fms.hr_crm.auth.access.SessionAccessCache;
import com.fms.hr_crm.auth.dto.*;
import com.fms.hr_crm.auth.entity.MembershipStatus;
import com.fms.hr_crm.auth.entity.RefreshToken;
import com.fms.hr_crm.auth.entity.SessionRevokeReason;
import com.fms.hr_crm.auth.entity.UserSession;
import com.fms.hr_crm.auth.entity.User;
import com.fms.hr_crm.auth.entity.UserStatus;
import com.fms.hr_crm.auth.entity.UserType;
import com.fms.hr_crm.auth.entity.LoginOutcome;
import com.fms.hr_crm.auth.entity.TenantMembership;
import com.fms.hr_crm.auth.login.LoginAttemptService;
import com.fms.hr_crm.auth.login.RefreshTokenService;
import com.fms.hr_crm.auth.repository.UserRepository;
import com.fms.hr_crm.common.api.platform.TenantDirectoryApi;
import com.fms.hr_crm.common.model.UserRole;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Service
@Slf4j
public class AuthService {

    private static final String NOT_ACCEPTED_YET =
            "This user has not accepted their invitation yet: resend or revoke the invitation instead";

    private final UserRepository userRepository;
    private final RefreshTokenService refreshTokens;
    private final LoginAttemptService loginAttempts;
    private final JwtService jwtService;
    private final org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;
    private final TenantDirectoryApi tenantDirectoryApi;
    private final UserAdministrationPolicy policy;
    private final MembershipService membershipService;
    private final SessionService sessionService;
    private final SessionAccessCache accessCache;
    private final boolean forcePasswordChange;

    public AuthService(
            UserRepository userRepository,
            RefreshTokenService refreshTokens,
            LoginAttemptService loginAttempts,
            JwtService jwtService,
            org.springframework.security.crypto.password.PasswordEncoder passwordEncoder,
            TenantDirectoryApi tenantDirectoryApi,
            UserAdministrationPolicy policy,
            MembershipService membershipService,
            SessionService sessionService,
            SessionAccessCache accessCache,
            @Value("${auth.users.force-password-change:true}") boolean forcePasswordChange) {
        this.userRepository = userRepository;
        this.refreshTokens = refreshTokens;
        this.loginAttempts = loginAttempts;
        this.jwtService = jwtService;
        this.passwordEncoder = passwordEncoder;
        this.tenantDirectoryApi = tenantDirectoryApi;
        this.policy = policy;
        this.membershipService = membershipService;
        this.sessionService = sessionService;
        this.accessCache = accessCache;
        this.forcePasswordChange = forcePasswordChange;
    }

    @Transactional
    public LoginResponse login(LoginRequest request) {
        return login(request, ClientInfo.UNKNOWN);
    }

    /**
     * Signs a user in: checks lockout, password, account, membership and tenant, then opens a session. Every attempt
     * goes into the login history; the transaction keeps those records when sign-in is refused.
     */
    @Transactional(noRollbackFor = AuthenticationException.class)
    public LoginResponse login(LoginRequest request, ClientInfo client) {
        // login field is named "username" in the request but holds an email address
        var user = findUserByEmail(request.username()).orElse(null);
        if (user == null || user.getStatus() == UserStatus.DELETED) {
            loginAttempts.record(null, request.username(), LoginOutcome.UNKNOWN_EMAIL, client);
            throw new BadCredentialsException("Invalid email or password");
        }
        loginAttempts.assertNotLockedOut(user, client);
        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            log.warn("Failed login attempt for: {}", request.username());
            loginAttempts.wrongPassword(user, client);
            throw new BadCredentialsException("Invalid email or password");
        }
        // checked after the password, so the answer says nothing about an account to someone without it
        try {
            refuseUnlessActive(user);
        } catch (AuthenticationException e) {
            loginAttempts.record(user.getId(), user.getEmail(), LoginOutcome.ACCOUNT_BLOCKED, client);
            throw e;
        }

        Optional<TenantMembership> membership;
        try {
            // For TENANT users, verify their tenant is not suspended or inactive
            if (user.getUserType() == UserType.TENANT && user.getTenantId() != null) {
                checkTenantStatus(user.getTenantId(), request.username());
            }
            membership = membershipService.requireActive(user);
        } catch (AuthenticationException e) {
            loginAttempts.record(user.getId(), user.getEmail(), LoginOutcome.ORGANISATION_BLOCKED, client);
            throw e;
        }
        var session = sessionService.open(user, membership, client);
        var accessToken = jwtService.generateToken(user, session);
        var refreshToken = refreshTokens.issue(user.getId(), session.getId());
        loginAttempts.succeeded(user, client);
        user.setLastLoginAt(LocalDateTime.now());
        userRepository.save(user);

        log.info("User {} ({}) logged in", user.getEmail(), user.getUserType());
        return buildLoginResponse(user, accessToken, refreshToken);
    }

    // keep the used token used, and a session ended for a stolen token ended
    @Transactional(noRollbackFor = {DisabledException.class, IllegalArgumentException.class})
    public LoginResponse refresh(String refreshTokenStr) {
        // rotate: the old token is used up here, a new pair is issued below
        var stored = refreshTokens.consume(refreshTokenStr);
        var user = userRepository.findById(stored.getUserId())
                .orElseThrow(() -> new IllegalStateException("User not found"));

        // A refresh must not outlive a suspension: same checks as login.
        if (user.getStatus() != UserStatus.ACTIVE) {
            log.warn("Refresh refused for {} account: {}", user.getStatus(), user.getEmail());
            throw new DisabledException("Account is " + user.getStatus().name().toLowerCase());
        }
        if (user.getUserType() == UserType.TENANT && user.getTenantId() != null) {
            checkTenantStatus(user.getTenantId(), user.getEmail());
        }
        membershipService.requireActive(user);
        var session = sessionFor(stored, user);
        sessionService.touch(session);

        var newAccessToken = jwtService.generateToken(user, session);
        var newRefreshToken = refreshTokens.issue(user.getId(), session.getId());

        log.info("Tokens rotated for {}", user.getEmail());
        return buildLoginResponse(user, newAccessToken, newRefreshToken);
    }

    @Transactional
    public void logout(String refreshTokenStr) {
        refreshTokens.revoke(refreshTokenStr)
                .ifPresent(rt -> {
                    if (rt.getSessionId() != null) {
                        sessionService.revoke(rt.getSessionId(), SessionRevokeReason.LOGOUT);
                    }
                    log.info("Signed out userId {}", rt.getUserId());
                });
    }

    public TokenValidationResponse validateToken(String token) {
        try {
            var claims = jwtService.validateToken(token);
            var userIdStr   = claims.get("userId",   String.class);
            var tenantIdStr = claims.get("tenantId", String.class);
            return new TokenValidationResponse(
                    true,
                    claims.getSubject(),
                    userIdStr   != null ? UUID.fromString(userIdStr)   : null,
                    claims.get("role", String.class),
                    tenantIdStr != null ? UUID.fromString(tenantIdStr) : null,
                    claims.get("userType", String.class)
            );
        } catch (Exception e) {
            log.debug("Token validation failed: {}", e.getMessage());
            return new TokenValidationResponse(false, null, null, null, null, null);
        }
    }

    /**
     * Creates a user. Platform admins may create any user; tenant admins may only create
     * TENANT users with a tenant role inside their own tenant. A welcome email with the login
     * details goes out after the transaction commits.
     */
    @Transactional
    public RegisterResponse register(RegisterRequest request, String callerEmail) {
        policy.assertMayCreate(callerEmail, request.userType(), request.role(), request.tenantId());
        if (userRepository.existsByNormalizedEmail(User.normalizeEmail(request.email()))) {
            throw new IllegalArgumentException("Email already registered");
        }

        var user = new User();
        user.setEmail(request.email());
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setFirstName(request.firstName());
        user.setLastName(request.lastName());
        user.setRole(request.role());
        user.setUserType(request.userType());
        user.setTenantId(request.tenantId());
        user.setMustChangePassword(forcePasswordChange);
        user.setPasswordChangedAt(LocalDateTime.now());

        var saved = userRepository.save(user);
        membershipService.ensureForUser(saved);
        log.info("Registered {} as {} / {} (by {})", request.email(), request.userType(), request.role(), callerEmail);
        return new RegisterResponse(saved.getId());
    }



    /**
     * Platform admin unlocks a suspended or inactive user, restoring their status to ACTIVE.
     */
    @Transactional
    public void unlockUser(String email) {
        var user = findUserByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + email));
        if (user.getStatus() == UserStatus.ACTIVE) {
            if (user.getLockedUntil() == null) {
                throw new IllegalStateException("User is already active");
            }
            loginAttempts.clearLockout(user);
            userRepository.save(user);
            log.info("Admin ended the sign-in lockout of {}", email);
            return;
        }
        if (user.getStatus() == UserStatus.INVITED) {
            throw new IllegalStateException(NOT_ACCEPTED_YET);
        }
        if (user.getStatus() == UserStatus.DELETED) {
            throw new IllegalStateException("A deleted user cannot be unlocked");
        }
        user.setStatus(UserStatus.ACTIVE);
        loginAttempts.clearLockout(user);
        userRepository.save(user);
        membershipService.setStatus(user, MembershipStatus.ACTIVE);
        accessCache.evictUser(user.getId());
        log.info("Admin unlocked user {}", email);
    }

    /**
     * Changes whether a login may be used. Any status other than ACTIVE revokes every refresh token,
     * so the user is signed out once their current access token expires.
     * A PLATFORM_ADMIN may change any user except themselves; a TENANT_ADMIN only tenant users of their own tenant.
     */
    @Transactional
    public void setUserStatus(UUID userId, UserStatus status, String callerEmail) {
        var user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + userId));
        policy.assertMayManage(callerEmail, user);
        if (status == UserStatus.INVITED || user.getStatus() == UserStatus.INVITED) {
            throw new IllegalStateException(NOT_ACCEPTED_YET);
        }
        if (status == UserStatus.DELETED || user.getStatus() == UserStatus.DELETED) {
            throw new IllegalStateException("Deleted users cannot change status; use delete for removal");
        }
        if (user.getStatus() == status) {
            log.debug("User {} already {}", user.getEmail(), status);
            return;
        }
        user.setStatus(status);
        userRepository.save(user);
        membershipService.setStatus(user, MembershipStatus.fromUserStatus(status));
        accessCache.evictUser(user.getId());
        if (status != UserStatus.ACTIVE) {
            sessionService.revokeAll(user.getId(), SessionRevokeReason.ACCOUNT_DISABLED);
        }
        log.info("User {} set to {} (by {})", user.getEmail(), status, callerEmail);
    }

    /**
     * Changes a tenant user's role. The access token carries the role, so every session ends and the user signs in
     * again with the new one. Same caller rules as {@link #setUserStatus}; only an owner may make someone an owner.
     */
    @Transactional
    public void setUserRole(UUID userId, UserRole role, String callerEmail) {
        var user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + userId));
        policy.assertMayManage(callerEmail, user);
        policy.assertMayAssign(callerEmail, role);
        if (user.getUserType() != UserType.TENANT || !UserRole.TENANT_ROLES.contains(role)) {
            throw new IllegalArgumentException("Only tenant roles can be given to tenant users");
        }
        if (user.getRole() == role) {
            return;
        }
        user.setRole(role);
        userRepository.save(user);
        membershipService.setRole(user, role);
        sessionService.revokeAll(user.getId(), SessionRevokeReason.ROLE_CHANGED);
        accessCache.evictUser(user.getId());
        log.info("User {} is now {} (by {})", user.getEmail(), role, callerEmail);
    }

    /**
     * Soft-deletes a login: status DELETED, email and name anonymised (so the address can be invited again),
     * password made unusable, every session ended. Records that point to the user stay for audit.
     */
    @Transactional
    public void deleteUser(UUID userId, String callerEmail) {
        var user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + userId));
        policy.assertMayManage(callerEmail, user);
        if (user.getStatus() == UserStatus.DELETED) {
            return;
        }
        if (user.getStatus() == UserStatus.INVITED) {
            throw new IllegalStateException(NOT_ACCEPTED_YET);
        }
        membershipService.setStatus(user, MembershipStatus.DEACTIVATED);
        var anonymous = "deleted-" + user.getId() + "@deleted.invalid";
        user.setEmail(anonymous);
        user.setFirstName("Deleted");
        user.setLastName("user");
        user.setPassword(passwordEncoder.encode(UUID.randomUUID().toString()));
        user.setStatus(UserStatus.DELETED);
        user.setDeletedAt(LocalDateTime.now());
        userRepository.save(user);
        sessionService.revokeAll(user.getId(), SessionRevokeReason.ACCOUNT_DISABLED);
        accessCache.evictUser(user.getId());
        log.info("User {} deleted and anonymised (by {})", user.getId(), callerEmail);
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    /** Refuses sign-in for every status but ACTIVE, with a message that says what to do. */
    private void refuseUnlessActive(User user) {
        switch (user.getStatus()) {
            case ACTIVE -> { }
            case INVITED -> throw new DisabledException(
                    "Accept your invitation from the email to activate your account first");
            case PENDING_VERIFICATION -> throw new DisabledException(
                    "Confirm your email address from the email we sent you first");
            case LOCKED -> throw new DisabledException(
                    "Your account is locked for security reasons. Contact support.");
            case SUSPENDED -> {
                log.warn("Login attempt for suspended account: {}", user.getEmail());
                throw new DisabledException("Account is suspended");
            }
            case DEACTIVATED -> throw new DisabledException("Account is deactivated");
            case DELETED -> throw new BadCredentialsException("Invalid email or password");
        }
    }

    /**
     * Asks the platform module whether the tenant is still active.
     * Throws {@link DisabledException} if the tenant is SUSPENDED or INACTIVE.
     */
    private void checkTenantStatus(UUID tenantId, String email) {
        try {
            var status = tenantDirectoryApi.getTenantStatus(tenantId);
            if (status.isSuspended()) {
                log.warn("Login blocked — tenant {} is SUSPENDED (user={})", tenantId, email);
                throw new DisabledException("Your organisation's account has been suspended. Please contact support.");
            }
            if (status.isInactive()) {
                log.warn("Login blocked — tenant {} is INACTIVE (user={})", tenantId, email);
                throw new DisabledException("Your organisation's account is inactive. Please contact support.");
            }
        } catch (DisabledException ex) {
            throw ex;
        } catch (Exception ex) {
            // Unknown tenant or lookup failure: fail open so users are not locked out by a platform-side problem
            log.error("Could not verify the status of tenant {}: {}", tenantId, ex.getMessage());
        }
    }

    private LoginResponse buildLoginResponse(User user, String accessToken, String refreshToken) {
        var userInfo = new UserInfo(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole().name(),
                user.getTenantId(),
                user.getUserType().name(),
                user.isEmailVerified()
        );
        return new LoginResponse(
                accessToken,
                refreshToken,
                jwtService.getExpirationMs() / 1000,
                user.isMustChangePassword(),
                userInfo
        );
    }

    private Optional<User> findUserByEmail(String email) {
        return userRepository.findByNormalizedEmail(User.normalizeEmail(email));
    }

    /**
     * The session a refresh token belongs to, which must still be active. Tokens issued before sessions existed
     * get a new session, so nobody is signed out by the upgrade.
     */
    private UserSession sessionFor(RefreshToken stored, User user) {
        if (stored.getSessionId() == null) {
            return sessionService.open(user, membershipService.ensureForUser(user), ClientInfo.UNKNOWN);
        }
        return sessionService.findActive(stored.getSessionId()).orElseThrow(() -> {
            log.warn("Refresh refused for {}: session {} has ended", user.getEmail(), stored.getSessionId());
            return new DisabledException("Your session has ended. Please sign in again.");
        });
    }

}
