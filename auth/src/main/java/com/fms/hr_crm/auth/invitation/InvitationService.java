package com.fms.hr_crm.auth.invitation;

import com.fms.hr_crm.auth.token.LinkUnavailableException;
import com.fms.hr_crm.auth.token.SecureTokens;

import com.fms.hr_crm.auth.access.SessionAccessCache;
import com.fms.hr_crm.auth.dto.InvitationPreviewResponse;
import com.fms.hr_crm.auth.entity.InvitationStatus;
import com.fms.hr_crm.auth.password.PasswordService;
import com.fms.hr_crm.auth.entity.MembershipStatus;
import com.fms.hr_crm.auth.entity.User;
import com.fms.hr_crm.auth.entity.UserInvitation;
import com.fms.hr_crm.auth.entity.UserStatus;
import com.fms.hr_crm.auth.entity.UserType;
import com.fms.hr_crm.auth.repository.TenantMembershipRepository;
import com.fms.hr_crm.auth.repository.UserInvitationRepository;
import com.fms.hr_crm.auth.repository.UserRepository;
import com.fms.hr_crm.auth.service.MembershipService;
import com.fms.hr_crm.auth.service.UserAdministrationPolicy;
import com.fms.hr_crm.common.api.auth.InvitationAcceptedEvent;
import com.fms.hr_crm.common.api.auth.InviteUserRequest;
import com.fms.hr_crm.common.api.auth.UserAccountApi;
import com.fms.hr_crm.common.api.auth.InviteUserResponse;
import com.fms.hr_crm.common.api.platform.TenantDirectoryApi;
import com.fms.hr_crm.common.model.UserRole;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Invitation-based onboarding (SaaS Phase 2.1). An admin invites someone by email and role; they get a single-use
 * link, set their own password and accept the terms, and only then can sign in. No password is ever emailed.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class InvitationService {


    private final UserRepository userRepository;
    private final UserInvitationRepository invitationRepository;
    private final TenantMembershipRepository membershipRepository;
    private final MembershipService membershipService;
    private final UserAdministrationPolicy policy;
    private final SecureTokens tokens;
    private final InvitationProperties properties;
    private final PasswordEncoder passwordEncoder;
    private final PasswordService passwordService;
    private final TenantDirectoryApi tenantDirectory;
    private final SessionAccessCache accessCache;
    private final ApplicationEventPublisher events;

    /** Creates a login that cannot sign in yet, with an invitation; the email goes out after commit. */
    @Transactional
    public InviteUserResponse invite(InviteUserRequest request, String callerEmail) {
        var role = UserRole.parse(request.role());
        var userType = UserType.valueOf(request.userType());
        if ((userType == UserType.TENANT) != (request.tenantId() != null)) {
            throw new IllegalArgumentException("Tenant users need a tenant; platform staff must have none");
        }
        policy.assertMayCreate(callerEmail, userType, role, request.tenantId());
        return inviteChecked(request, role, userType, callerEmail);
    }

    /**
     * Invites the first owner of a new tenant, for provisioning: no signed-in caller is needed (a customer signing up
     * has none), so it is refused once the tenant has any member.
     *
     * @param createdBy a platform admin's email, or {@code self-sign-up}
     */
    @Transactional
    public InviteUserResponse inviteFirstOwner(UUID tenantId, String email, String firstName, String lastName,
                                               String createdBy) {
        if (tenantId == null) {
            throw new IllegalArgumentException("A tenant is needed");
        }
        var already = userRepository.findByNormalizedEmail(User.normalizeEmail(email))
                .filter(u -> membershipService.find(u.getId(), tenantId).isPresent());
        if (already.isPresent()) {
            // a retried provisioning step: the invitation went out last time
            log.info("First owner {} of tenant {} was already invited", email, tenantId);
            return new InviteUserResponse(already.get().getId(), null);
        }
        if (membershipRepository.existsByTenantId(tenantId)) {
            throw new IllegalStateException("This organisation already has members");
        }
        log.info("Inviting the first owner of tenant {} ({})", tenantId, createdBy);
        return inviteChecked(new InviteUserRequest(email, firstName, lastName, UserRole.TENANT_OWNER.name(),
                UserType.TENANT.name(), tenantId), UserRole.TENANT_OWNER, UserType.TENANT, createdBy);
    }

    /** Whether this email may own a new organisation: no account, or an accepted account of a tenant user. */
    public boolean mayOwnNewTenant(String email) {
        return userRepository.findByNormalizedEmail(User.normalizeEmail(email))
                .map(u -> u.getUserType() == UserType.TENANT && u.getStatus() != UserStatus.INVITED)
                .orElse(true);
    }

    private InviteUserResponse inviteChecked(InviteUserRequest request, UserRole role, UserType userType,
                                             String callerEmail) {
        var existing = userRepository.findByNormalizedEmail(User.normalizeEmail(request.email()));
        if (existing.isPresent()) {
            var account = existing.get();
            if (account.getStatus() != UserStatus.INVITED && account.getUserType() == UserType.TENANT
                    && userType == UserType.TENANT) {
                return inviteExistingAccount(account, request.tenantId(), role, callerEmail);
            }
            throw new IllegalStateException(account.getStatus() == UserStatus.INVITED
                    ? request.email() + " has already been invited: resend the invitation instead"
                    : "Email already registered");
        }

        var user = new User();
        user.setEmail(request.email());
        user.setFirstName(request.firstName());
        user.setLastName(request.lastName());
        user.setRole(role);
        user.setUserType(userType);
        user.setTenantId(request.tenantId());
        user.setStatus(UserStatus.INVITED);
        user.setPassword(passwordEncoder.encode(tokens.newToken()));   // unknown to anyone until they accept
        user.setMustChangePassword(false);
        var saved = userRepository.save(user);
        membershipService.ensureForUser(saved);

        var now = LocalDateTime.now();
        var invitation = new UserInvitation();
        invitation.setUserId(saved.getId());
        invitation.setTenantId(saved.getTenantId());
        invitation.setEmail(saved.getEmail());
        invitation.setRole(role);
        invitation.setInvitedBy(callerEmail);
        var token = issueToken(invitation, now);
        invitationRepository.save(invitation);

        log.info("Invited {} as {} / {} to tenant {} (by {})", saved.getEmail(), userType, role,
                saved.getTenantId(), callerEmail);
        publishSent(saved, invitation, token);
        return new InviteUserResponse(saved.getId(), invitation.getExpiresAt());
    }

    /**
     * Someone who already has an account (in another organisation) is invited to this one: a membership waiting
     * for them, and an emailed link. Their password and other organisations stay as they are.
     */
    private InviteUserResponse inviteExistingAccount(User account, UUID tenantId, UserRole role, String callerEmail) {
        membershipService.invite(account, tenantId, role);
        var invitation = new UserInvitation();
        invitation.setUserId(account.getId());
        invitation.setTenantId(tenantId);
        invitation.setEmail(account.getEmail());
        invitation.setRole(role);
        invitation.setInvitedBy(callerEmail);
        var token = issueToken(invitation, LocalDateTime.now());
        invitationRepository.save(invitation);
        log.info("Invited existing account {} as {} to tenant {} (by {})", account.getEmail(), role, tenantId, callerEmail);
        publishSent(account, invitation, token);
        return new InviteUserResponse(account.getId(), invitation.getExpiresAt());
    }

    /** Sends a new link to an invited user; the previous link stops working. Limited by cooldown and send count. */
    @Transactional
    public InviteUserResponse resend(UUID userId, String callerEmail) {
        var pending = pending(userId, callerEmail);
        var user = pending.user();
        var invitation = pending.invitation();
        var now = LocalDateTime.now();
        if (invitation.getLastSentAt().plus(properties.resendCooldown()).isAfter(now)) {
            throw new IllegalStateException("The invitation was sent moments ago. Please wait a minute before resending.");
        }
        if (invitation.getSendCount() >= properties.maxSends()) {
            throw new IllegalStateException("This invitation has been sent " + invitation.getSendCount()
                    + " times. Revoke it and invite the person again if needed.");
        }
        var token = issueToken(invitation, now);
        invitation.setSendCount(invitation.getSendCount() + 1);
        invitationRepository.save(invitation);

        log.info("Invitation of {} resent ({} sends, by {})", user.getEmail(), invitation.getSendCount(), callerEmail);
        publishSent(user, invitation, token);
        return new InviteUserResponse(user.getId(), invitation.getExpiresAt());
    }

    /** Withdraws an invitation that was not accepted and removes the login it created; the row stays for audit. */
    @Transactional
    public void revoke(UUID userId, String callerEmail) {
        var pending = pending(userId, callerEmail);
        var user = pending.user();
        var invitation = pending.invitation();
        invitation.setStatus(InvitationStatus.REVOKED);
        invitation.setRevokedAt(LocalDateTime.now());
        invitationRepository.save(invitation);
        if (user.getStatus() != UserStatus.INVITED) {
            // an existing account: only the membership waiting for them goes
            membershipService.find(userId, invitation.getTenantId())
                    .filter(m -> m.getStatus() == MembershipStatus.INVITED)
                    .ifPresent(membershipService::delete);
            log.info("Invitation of {} to tenant {} revoked (by {})", user.getEmail(), invitation.getTenantId(), callerEmail);
            return;
        }
        membershipRepository.deleteAllByUserId(userId);
        userRepository.delete(user);
        accessCache.evictUser(userId);
        log.info("Invitation of {} revoked and pending login removed (by {})", user.getEmail(), callerEmail);
    }

    /** What the accept page shows before the person sets a password. */
    @Transactional(readOnly = true)
    public InvitationPreviewResponse preview(String token) {
        var invitation = usableInvitation(token);
        var user = invitedUserOf(invitation);
        return new InvitationPreviewResponse(user.getEmail(), user.getFirstName(), user.getLastName(),
                workspaceName(invitation.getTenantId()), invitation.getRole().name(), invitation.getExpiresAt(),
                user.getStatus() != UserStatus.INVITED);
    }

    /** Sets the password, records consent, activates login and membership, and uses up the invitation. */
    @Transactional
    public void accept(String token, String password, boolean termsAccepted) {
        if (!termsAccepted) {
            throw new IllegalArgumentException("Please accept the terms of service and privacy policy");
        }
        var invitation = usableInvitation(token);
        activate(invitation, invitedUserOf(invitation), password);
    }

    /** {@link #accept} without the emailed token, for seed data only (the local demo tenant). */
    @Transactional
    public void acceptForSeed(UUID userId, String password) {
        var invitation = invitationRepository.findFirstByUserIdAndStatus(userId, InvitationStatus.PENDING)
                .orElseThrow(() -> new IllegalStateException("No pending invitation for user " + userId));
        activate(invitation, invitedUserOf(invitation), password);
    }

    private void activate(UserInvitation invitation, User user, String password) {
        var now = LocalDateTime.now();
        if (user.getStatus() != UserStatus.INVITED) {
            joinWithExistingAccount(invitation, user, now);
            return;
        }
        if (!StringUtils.hasText(password)) {
            throw new IllegalArgumentException("Choose a password for your account");
        }
        passwordService.change(user, password, false);   // the old hash was random, not a password they knew
        user.setMustChangePassword(false);
        user.setEmailVerified(true);           // they opened the link sent to this address
        user.setTermsAcceptedAt(now);
        user.setStatus(UserStatus.ACTIVE);
        userRepository.save(user);
        membershipService.setStatus(user, MembershipStatus.ACTIVE);

        invitation.setStatus(InvitationStatus.ACCEPTED);
        invitation.setAcceptedAt(now);
        invitationRepository.save(invitation);
        accessCache.evictUser(user.getId());

        log.info("Invitation accepted: {} is now active in tenant {}", user.getEmail(), user.getTenantId());
        events.publishEvent(new InvitationAcceptedEvent(user.getId(), user.getTenantId(), user.getEmail()));
        events.publishEvent(new AccountActivatedEvent(user.getEmail(), user.getFirstName(),
                workspaceName(user.getTenantId())));
    }

    /** An existing account accepts: the waiting membership becomes active; the password is not touched. */
    private void joinWithExistingAccount(UserInvitation invitation, User user, LocalDateTime now) {
        var membership = membershipService.find(user.getId(), invitation.getTenantId())
                .filter(m -> m.getStatus() == MembershipStatus.INVITED)
                .orElseThrow(() -> new LinkUnavailableException("This invitation can no longer be used"));
        membershipService.setStatus(membership, MembershipStatus.ACTIVE);
        invitation.setStatus(InvitationStatus.ACCEPTED);
        invitation.setAcceptedAt(now);
        invitationRepository.save(invitation);
        log.info("Invitation accepted: {} joined tenant {} with their existing account", user.getEmail(),
                invitation.getTenantId());
        events.publishEvent(new InvitationAcceptedEvent(user.getId(), invitation.getTenantId(), user.getEmail()));
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private record Pending(User user, UserInvitation invitation) {}

    /** The pending invitation of this user in the caller's organisation (any, for platform staff). */
    private Pending pending(UUID userId, String callerEmail) {
        var user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + userId));
        var scope = policy.assertMayManage(callerEmail, user);
        var invitation = (scope == null
                ? invitationRepository.findFirstByUserIdAndStatus(userId, InvitationStatus.PENDING)
                : invitationRepository.findFirstByUserIdAndTenantIdAndStatus(userId, scope, InvitationStatus.PENDING))
                .orElseThrow(() -> new IllegalStateException(user.getEmail() + " has already accepted their invitation"));
        return new Pending(user, invitation);
    }

    private String issueToken(UserInvitation invitation, LocalDateTime now) {
        var token = tokens.newToken();
        invitation.setTokenHash(tokens.hash(token));
        invitation.setExpiresAt(now.plus(properties.expiry()));
        invitation.setLastSentAt(now);
        return token;
    }

    private void publishSent(User user, UserInvitation invitation, String token) {
        boolean activation = UserAccountApi.SELF_SIGN_UP.equals(invitation.getInvitedBy());
        events.publishEvent(new InvitationSentEvent(user.getEmail(), user.getFirstName(),
                workspaceName(invitation.getTenantId()), invitation.getRole(), token, invitation.getExpiresAt(),
                activation));
    }

    private UserInvitation usableInvitation(String token) {
        if (!StringUtils.hasText(token)) {
            throw new LinkUnavailableException("This invitation link is not valid");
        }
        var invitation = invitationRepository.findByTokenHash(tokens.hash(token)).orElseThrow(() ->
                new LinkUnavailableException("This invitation link is not valid, or a newer one has been sent"));
        switch (invitation.getStatus()) {
            case ACCEPTED -> throw new LinkUnavailableException(
                    "This invitation has already been used. Please sign in.");
            case REVOKED -> throw new LinkUnavailableException("This invitation has been withdrawn");
            case PENDING -> { }
        }
        if (invitation.isExpired(LocalDateTime.now())) {
            throw new LinkUnavailableException(
                    "This invitation has expired. Ask your administrator to send a new one.");
        }
        return invitation;
    }

    /** The person an invitation is for: a new account, or an existing one with a membership waiting. */
    private User invitedUserOf(UserInvitation invitation) {
        return userRepository.findById(invitation.getUserId())
                .filter(user -> user.getStatus() == UserStatus.INVITED || (user.getStatus() == UserStatus.ACTIVE
                        && membershipService.find(user.getId(), invitation.getTenantId())
                                .filter(m -> m.getStatus() == MembershipStatus.INVITED).isPresent()))
                .orElseThrow(() -> new LinkUnavailableException("This invitation can no longer be used"));
    }

    private String workspaceName(UUID tenantId) {
        if (tenantId == null) {
            return null;
        }
        try {
            return tenantDirectory.getTenantStatus(tenantId).name();
        } catch (RuntimeException e) {
            log.debug("No name for tenant {}: {}", tenantId, e.getMessage());
            return null;
        }
    }
}
