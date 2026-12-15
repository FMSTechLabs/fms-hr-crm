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
import com.fms.hr_crm.auth.event.UserCreatedEvent;
import com.fms.hr_crm.auth.repository.RefreshTokenRepository;
import com.fms.hr_crm.auth.repository.UserRepository;
import com.fms.hr_crm.common.api.platform.TenantDirectoryApi;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fms.hr_crm.common.model.UserRole;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
@Slf4j
public class AuthService {

    private static final Set<UserRole> TENANT_ROLES =
            EnumSet.of(UserRole.TENANT_ADMIN, UserRole.TENANT_AGENT, UserRole.TENANT_VIEWER);

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtService jwtService;
    private final org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;
    private final TenantDirectoryApi tenantDirectoryApi;
    private final ApplicationEventPublisher eventPublisher;
    private final MembershipService membershipService;
    private final SessionService sessionService;
    private final SessionAccessCache accessCache;
    private final long refreshTokenExpirationDays;
    private final boolean forcePasswordChange;

    public AuthService(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            JwtService jwtService,
            org.springframework.security.crypto.password.PasswordEncoder passwordEncoder,
            TenantDirectoryApi tenantDirectoryApi,
            ApplicationEventPublisher eventPublisher,
            MembershipService membershipService,
            SessionService sessionService,
            SessionAccessCache accessCache,
            @Value("${auth.refresh-token.expiration-days:7}") long refreshTokenExpirationDays,
            @Value("${auth.users.force-password-change:true}") boolean forcePasswordChange) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.jwtService = jwtService;
        this.passwordEncoder = passwordEncoder;
        this.tenantDirectoryApi = tenantDirectoryApi;
        this.eventPublisher = eventPublisher;
        this.membershipService = membershipService;
        this.sessionService = sessionService;
        this.accessCache = accessCache;
        this.refreshTokenExpirationDays = refreshTokenExpirationDays;
        this.forcePasswordChange = forcePasswordChange;
    }

    @Transactional
    public LoginResponse login(LoginRequest request) {
        return login(request, ClientInfo.UNKNOWN);
    }

    /** Signs a user in: checks password, account, membership and tenant, then opens a session. */
    @Transactional
    public LoginResponse login(LoginRequest request, ClientInfo client) {
        // login field is named "username" in the request but holds an email address
        var user = findUserByEmail(request.username())
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));

        if (user.getStatus() == UserStatus.SUSPENDED) {
            log.warn("Login attempt for suspended account: {}", request.username());
            throw new DisabledException("Account is suspended");
        }
        if (user.getStatus() == UserStatus.INACTIVE) {
            throw new DisabledException("Account is inactive");
        }
        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            log.warn("Failed login attempt for: {}", request.username());
            throw new BadCredentialsException("Invalid email or password");
        }

        // For TENANT users, verify their tenant is not suspended or inactive
        if (user.getUserType() == UserType.TENANT && user.getTenantId() != null) {
            checkTenantStatus(user.getTenantId(), request.username());
        }

        var membership = membershipService.requireActive(user);
        var session = sessionService.open(user, membership, client);
        var accessToken = jwtService.generateToken(user, session);
        var refreshToken = issueRefreshToken(user.getId(), session.getId());
        user.setLastLoginAt(LocalDateTime.now());
        userRepository.save(user);

        log.info("User {} ({}) logged in", user.getEmail(), user.getUserType());
        return buildLoginResponse(user, accessToken, refreshToken);
    }

    @Transactional(noRollbackFor = DisabledException.class)   // keep the revoked token revoked
    public LoginResponse refresh(String refreshTokenStr) {
        var stored = refreshTokenRepository.findByTokenAndRevokedFalse(refreshTokenStr)
                .orElseThrow(() -> new IllegalArgumentException("Invalid or expired refresh token"));

        if (stored.getExpiresAt().isBefore(LocalDateTime.now())) {
            stored.setRevoked(true);
            refreshTokenRepository.save(stored);
            throw new IllegalArgumentException("Refresh token has expired");
        }

        var user = userRepository.findById(stored.getUserId())
                .orElseThrow(() -> new IllegalStateException("User not found"));

        // rotate: revoke old, issue new pair
        stored.setRevoked(true);
        refreshTokenRepository.save(stored);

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
        var newRefreshToken = issueRefreshToken(user.getId(), session.getId());

        log.info("Tokens rotated for {}", user.getEmail());
        return buildLoginResponse(user, newAccessToken, newRefreshToken);
    }

    @Transactional
    public void logout(String refreshTokenStr) {
        refreshTokenRepository.findByTokenAndRevokedFalse(refreshTokenStr)
                .ifPresent(rt -> {
                    rt.setRevoked(true);
                    refreshTokenRepository.save(rt);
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
        assertCallerMayRegister(request, callerEmail);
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
        eventPublisher.publishEvent(new UserCreatedEvent(
                saved.getEmail(), saved.getFirstName(), saved.getLastName(), saved.getRole(), saved.getUserType(),
                request.tenantName(), request.password(), saved.isMustChangePassword(), callerEmail));
        return new RegisterResponse(saved.getId());
    }

    private void assertCallerMayRegister(RegisterRequest request, String callerEmail) {
        var caller = findUserByEmail(callerEmail)
                .orElseThrow(() -> new AccessDeniedException("Unknown caller"));
        if (caller.getRole() == UserRole.PLATFORM_ADMIN) {
            return;
        }
        boolean tenantAdminInOwnTenant = caller.getRole() == UserRole.TENANT_ADMIN
                && request.userType() == UserType.TENANT
                && TENANT_ROLES.contains(request.role())
                && caller.getTenantId() != null
                && caller.getTenantId().equals(request.tenantId());
        if (!tenantAdminInOwnTenant) {
            log.warn("Register refused: {} ({}) tried to create {} / {} in tenant {}",
                    callerEmail, caller.getRole(), request.userType(), request.role(), request.tenantId());
            throw new AccessDeniedException("You may only create users in your own tenant");
        }
    }

    @Transactional
    public void changePassword(String email, String currentPassword, String newPassword) {
        var user = findUserByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new BadCredentialsException("Current password is incorrect");
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        user.setMustChangePassword(false);
        user.setPasswordChangedAt(LocalDateTime.now());
        userRepository.save(user);

        // Invalidate all existing sessions
        sessionService.revokeAll(user.getId(), SessionRevokeReason.PASSWORD_CHANGED);
        log.info("Password changed for {}", email);
    }

    /**
     * Platform admin resets a user's password without needing their current password.
     * All existing sessions are invalidated.
     */
    @Transactional
    public void adminResetPassword(String email, String newPassword) {
        var user = findUserByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + email));
        user.setPassword(passwordEncoder.encode(newPassword));
        user.setMustChangePassword(true);
        user.setPasswordChangedAt(LocalDateTime.now());
        userRepository.save(user);
        sessionService.revokeAll(user.getId(), SessionRevokeReason.PASSWORD_RESET);
        log.info("Admin reset password for {}", email);
    }

    /**
     * Platform admin unlocks a suspended or inactive user, restoring their status to ACTIVE.
     */
    @Transactional
    public void unlockUser(String email) {
        var user = findUserByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + email));
        if (user.getStatus() == UserStatus.ACTIVE) {
            throw new IllegalStateException("User is already active");
        }
        user.setStatus(UserStatus.ACTIVE);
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
        assertCallerMayManage(user, callerEmail);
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

    private void assertCallerMayManage(User target, String callerEmail) {
        var caller = findUserByEmail(callerEmail)
                .orElseThrow(() -> new AccessDeniedException("Unknown caller"));
        if (caller.getId() != null && caller.getId().equals(target.getId())) {
            throw new AccessDeniedException("You can't change the status of your own account");
        }
        if (caller.getRole() == UserRole.PLATFORM_ADMIN) {
            return;
        }
        boolean tenantAdminInOwnTenant = caller.getRole() == UserRole.TENANT_ADMIN
                && target.getUserType() == UserType.TENANT
                && caller.getTenantId() != null
                && caller.getTenantId().equals(target.getTenantId());
        if (!tenantAdminInOwnTenant) {
            log.warn("Status change refused: {} ({}) tried to change {}", callerEmail, caller.getRole(), target.getEmail());
            throw new AccessDeniedException("You may only manage users in your own tenant");
        }
    }

    // ── helpers ──────────────────────────────────────────────────────────────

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
                user.getUserType().name()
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

    private String issueRefreshToken(UUID userId, UUID sessionId) {
        var rt = new RefreshToken();
        rt.setToken(UUID.randomUUID().toString());
        rt.setUserId(userId);
        rt.setSessionId(sessionId);
        rt.setExpiresAt(LocalDateTime.now().plusDays(refreshTokenExpirationDays));
        refreshTokenRepository.save(rt);
        return rt.getToken();
    }
}
