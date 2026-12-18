package com.fms.hr_crm.auth.invitation;

import com.fms.hr_crm.auth.token.LinkUnavailableException;
import com.fms.hr_crm.auth.token.SecureTokens;

import com.fms.hr_crm.auth.access.SessionAccessCache;
import com.fms.hr_crm.auth.entity.InvitationStatus;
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
import com.fms.hr_crm.common.api.platform.TenantDirectoryApi;
import com.fms.hr_crm.common.api.platform.TenantStatusResponse;
import com.fms.hr_crm.common.model.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class InvitationServiceTest {

    private final UserRepository users = mock(UserRepository.class);
    private final UserInvitationRepository invitations = mock(UserInvitationRepository.class);
    private final TenantMembershipRepository memberships = mock(TenantMembershipRepository.class);
    private final MembershipService membershipService = mock(MembershipService.class);
    private final UserAdministrationPolicy policy = mock(UserAdministrationPolicy.class);
    private final SecureTokens tokens = new SecureTokens();
    private final InvitationProperties properties = new InvitationProperties(Duration.ofHours(48), Duration.ofMinutes(1), 3);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final com.fms.hr_crm.auth.password.PasswordService passwords = new com.fms.hr_crm.auth.password.PasswordService(
            new com.fms.hr_crm.auth.password.PasswordPolicy(new com.fms.hr_crm.auth.password.AccountSecurityProperties(8, 5,
                    Duration.ofHours(1), Duration.ofHours(24), 3)),
            encoder, mock(com.fms.hr_crm.auth.repository.PasswordHistoryRepository.class),
            new com.fms.hr_crm.auth.password.AccountSecurityProperties(8, 5, Duration.ofHours(1), Duration.ofHours(24), 3));
    private final TenantDirectoryApi directory = mock(TenantDirectoryApi.class);
    private final SessionAccessCache cache = mock(SessionAccessCache.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final InvitationService service = new InvitationService(users, invitations, memberships, membershipService,
            policy, tokens, properties, encoder, passwords, directory, cache, events);

    private final UUID tenant = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        when(encoder.encode(any())).thenAnswer(inv -> "hash:" + inv.getArgument(0));
        when(users.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            if (u.getId() == null) u.setId(UUID.randomUUID());
            return u;
        });
        when(invitations.save(any(UserInvitation.class))).thenAnswer(inv -> inv.getArgument(0));
        when(directory.getTenantStatus(tenant)).thenReturn(new TenantStatusResponse(tenant, "ACTIVE", "Acme"));
    }

    private InviteUserRequest request() {
        return new InviteUserRequest("ravi@x.local", "Ravi", "A", "SALES_AGENT", "TENANT", tenant);
    }

    // ── first owner of a new organisation ──

    @Test
    void theFirstOwnerOfASignUpIsInvitedWithoutACallerAndGetsTheActivationEmail() {
        when(users.findByNormalizedEmail("owner@new.local")).thenReturn(Optional.empty());

        service.inviteFirstOwner(tenant, "owner@new.local", "Olga", "O", "self-sign-up");

        verify(policy, never()).assertMayCreate(any(), any(), any(), any());
        var sent = ArgumentCaptor.forClass(Object.class);
        verify(events, atLeastOnce()).publishEvent(sent.capture());
        assertThat(sent.getAllValues()).anySatisfy(e -> {
            assertThat(e).isInstanceOf(InvitationSentEvent.class);
            assertThat(((InvitationSentEvent) e).activation()).isTrue();
            assertThat(((InvitationSentEvent) e).role()).isEqualTo(UserRole.TENANT_OWNER);
        });
    }

    @Test
    void aBackOfficeFirstOwnerGetsAnOrdinaryInvitation() {
        when(users.findByNormalizedEmail("owner@new.local")).thenReturn(Optional.empty());

        service.inviteFirstOwner(tenant, "owner@new.local", "Olga", "O", "staff@platform.local");

        var sent = ArgumentCaptor.forClass(Object.class);
        verify(events, atLeastOnce()).publishEvent(sent.capture());
        assertThat(sent.getAllValues()).anySatisfy(e -> assertThat(((InvitationSentEvent) e).activation()).isFalse());
    }

    @Test
    void aSecondFirstOwnerIsRefusedOnceTheOrganisationHasMembers() {
        when(users.findByNormalizedEmail("other@new.local")).thenReturn(Optional.empty());
        when(memberships.existsByTenantId(tenant)).thenReturn(true);

        assertThatThrownBy(() -> service.inviteFirstOwner(tenant, "other@new.local", "O", "O", "self-sign-up"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aRetriedFirstOwnerInvitationReturnsTheOneAlreadySent() {
        var owner = new User();
        owner.setId(UUID.randomUUID());
        when(users.findByNormalizedEmail("owner@new.local")).thenReturn(Optional.of(owner));
        when(membershipService.find(owner.getId(), tenant))
                .thenReturn(Optional.of(new com.fms.hr_crm.auth.entity.TenantMembership()));

        assertThat(service.inviteFirstOwner(tenant, "owner@new.local", "O", "O", "self-sign-up").userId())
                .isEqualTo(owner.getId());
        verify(invitations, never()).save(any());
    }

    @Test
    void aFirstOwnerNeedsATenant() {
        assertThatThrownBy(() -> service.inviteFirstOwner(null, "a@b.local", "A", "B", "x"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void onlyNewAddressesAndActiveTenantAccountsMayOwnANewOrganisation() {
        when(users.findByNormalizedEmail("new@x.local")).thenReturn(Optional.empty());
        assertThat(service.mayOwnNewTenant("new@x.local")).isTrue();

        var member = new User();
        member.setUserType(UserType.TENANT);
        member.setStatus(UserStatus.ACTIVE);
        when(users.findByNormalizedEmail("member@x.local")).thenReturn(Optional.of(member));
        assertThat(service.mayOwnNewTenant("member@x.local")).isTrue();

        var invited = new User();
        invited.setUserType(UserType.TENANT);
        invited.setStatus(UserStatus.INVITED);
        when(users.findByNormalizedEmail("invited@x.local")).thenReturn(Optional.of(invited));
        assertThat(service.mayOwnNewTenant("invited@x.local")).isFalse();

        var staff = new User();
        staff.setUserType(UserType.PLATFORM);
        staff.setStatus(UserStatus.ACTIVE);
        when(users.findByNormalizedEmail("staff@x.local")).thenReturn(Optional.of(staff));
        assertThat(service.mayOwnNewTenant("staff@x.local")).isFalse();
    }

    // ── invite ──

    @Test
    void inviteCreatesAnInvitedLoginAndStoresOnlyTheTokenHash() {
        var response = service.invite(request(), "admin@x.local");

        var user = ArgumentCaptor.forClass(User.class);
        verify(users).save(user.capture());
        assertThat(user.getValue().getStatus()).isEqualTo(UserStatus.INVITED);
        assertThat(user.getValue().getTenantId()).isEqualTo(tenant);
        verify(membershipService).ensureForUser(user.getValue());

        var invitation = ArgumentCaptor.forClass(UserInvitation.class);
        verify(invitations).save(invitation.capture());
        var event = ArgumentCaptor.forClass(InvitationSentEvent.class);
        verify(events).publishEvent(event.capture());
        assertThat(invitation.getValue().getTokenHash()).isEqualTo(tokens.hash(event.getValue().token()))
                .isNotEqualTo(event.getValue().token());
        assertThat(invitation.getValue().getStatus()).isEqualTo(InvitationStatus.PENDING);
        assertThat(invitation.getValue().getExpiresAt()).isAfter(LocalDateTime.now().plusHours(47));
        assertThat(event.getValue().workspaceName()).isEqualTo("Acme");
        assertThat(event.getValue().toString()).doesNotContain(event.getValue().token());
        assertThat(response.userId()).isEqualTo(user.getValue().getId());
    }

    @Test
    void inviteIsRefusedWhenThePolicySaysNo() {
        doThrow(new AccessDeniedException("no")).when(policy)
                .assertMayCreate("agent@x.local", UserType.TENANT, UserRole.SALES_AGENT, tenant);
        assertThatThrownBy(() -> service.invite(request(), "agent@x.local")).isInstanceOf(AccessDeniedException.class);
        verify(users, never()).save(any());
        verifyNoInteractions(events);
    }

    @Test
    void aSecondInvitationToTheSameEmailIsRefused() {
        var existing = new User();
        existing.setStatus(UserStatus.INVITED);
        when(users.findByNormalizedEmail("ravi@x.local")).thenReturn(Optional.of(existing));
        assertThatThrownBy(() -> service.invite(request(), "admin@x.local"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("resend");
        verify(users, never()).save(any());
    }

    @Test
    void anEmailWithALoginCannotBeInvited() {
        when(users.findByNormalizedEmail("ravi@x.local")).thenReturn(Optional.of(new User()));
        assertThatThrownBy(() -> service.invite(request(), "admin@x.local"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("already registered");
    }

    @Test
    void tenantUsersNeedATenant() {
        var request = new InviteUserRequest("ravi@x.local", "Ravi", "A", "SALES_AGENT", "TENANT", null);
        assertThatThrownBy(() -> service.invite(request, "admin@x.local")).isInstanceOf(IllegalArgumentException.class);
    }

    // ── resend / revoke ──

    private User invitedUser() {
        var user = new User();
        user.setId(UUID.randomUUID());
        user.setEmail("ravi@x.local");
        user.setFirstName("Ravi");
        user.setRole(UserRole.SALES_AGENT);
        user.setUserType(UserType.TENANT);
        user.setTenantId(tenant);
        user.setStatus(UserStatus.INVITED);
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
        return user;
    }

    private UserInvitation pending(User user, String token, LocalDateTime lastSent, LocalDateTime expires) {
        var invitation = new UserInvitation();
        invitation.setId(UUID.randomUUID());
        invitation.setUserId(user.getId());
        invitation.setTenantId(tenant);
        invitation.setEmail(user.getEmail());
        invitation.setRole(user.getRole());
        invitation.setTokenHash(tokens.hash(token));
        invitation.setLastSentAt(lastSent);
        invitation.setExpiresAt(expires);
        when(invitations.findFirstByUserIdAndStatus(user.getId(), InvitationStatus.PENDING))
                .thenReturn(Optional.of(invitation));
        when(invitations.findByTokenHash(tokens.hash(token))).thenReturn(Optional.of(invitation));
        return invitation;
    }

    @Test
    void resendReplacesTheTokenAndExtendsTheExpiry() {
        var user = invitedUser();
        var invitation = pending(user, "old", LocalDateTime.now().minusHours(50), LocalDateTime.now().minusHours(2));

        service.resend(user.getId(), "admin@x.local");

        assertThat(invitation.getTokenHash()).isNotEqualTo(tokens.hash("old"));
        assertThat(invitation.getExpiresAt()).isAfter(LocalDateTime.now().plusHours(47));
        assertThat(invitation.getSendCount()).isEqualTo(2);
        verify(policy).assertMayManage("admin@x.local", user);
        verify(events).publishEvent(any(InvitationSentEvent.class));
    }

    @Test
    void resendRightAfterASendIsRefused() {
        var user = invitedUser();
        pending(user, "t", LocalDateTime.now().minusSeconds(5), LocalDateTime.now().plusHours(40));
        assertThatThrownBy(() -> service.resend(user.getId(), "admin@x.local")).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(events);
    }

    @Test
    void resendStopsAtTheSendLimit() {
        var user = invitedUser();
        pending(user, "t", LocalDateTime.now().minusHours(1), LocalDateTime.now().plusHours(40)).setSendCount(3);
        assertThatThrownBy(() -> service.resend(user.getId(), "admin@x.local"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("3 times");
    }

    @Test
    void resendIsRefusedForAnActiveUser() {
        var user = invitedUser();
        user.setStatus(UserStatus.ACTIVE);
        assertThatThrownBy(() -> service.resend(user.getId(), "admin@x.local")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void revokeWithdrawsTheInvitationAndRemovesThePendingLogin() {
        var user = invitedUser();
        var invitation = pending(user, "t", LocalDateTime.now(), LocalDateTime.now().plusHours(40));

        service.revoke(user.getId(), "admin@x.local");

        assertThat(invitation.getStatus()).isEqualTo(InvitationStatus.REVOKED);
        assertThat(invitation.getRevokedAt()).isNotNull();
        verify(memberships).deleteAllByUserId(user.getId());
        verify(users).delete(user);
    }

    // ── preview / accept ──

    @Test
    void previewShowsWhoIsInvitedWhere() {
        var user = invitedUser();
        pending(user, "tok", LocalDateTime.now(), LocalDateTime.now().plusHours(40));
        var preview = service.preview("tok");
        assertThat(preview.email()).isEqualTo("ravi@x.local");
        assertThat(preview.workspaceName()).isEqualTo("Acme");
        assertThat(preview.role()).isEqualTo("SALES_AGENT");
    }

    @Test
    void anUnknownTokenIsUnavailable() {
        assertThatThrownBy(() -> service.preview("nope")).isInstanceOf(LinkUnavailableException.class);
        assertThatThrownBy(() -> service.preview(" ")).isInstanceOf(LinkUnavailableException.class);
    }

    @Test
    void anExpiredTokenIsUnavailable() {
        var user = invitedUser();
        pending(user, "tok", LocalDateTime.now().minusHours(49), LocalDateTime.now().minusMinutes(1));
        assertThatThrownBy(() -> service.accept("tok", "Password1!", true))
                .isInstanceOf(LinkUnavailableException.class).hasMessageContaining("expired");
    }

    @Test
    void aUsedOrRevokedTokenIsUnavailable() {
        var user = invitedUser();
        var invitation = pending(user, "tok", LocalDateTime.now(), LocalDateTime.now().plusHours(40));
        invitation.setStatus(InvitationStatus.ACCEPTED);
        assertThatThrownBy(() -> service.preview("tok")).hasMessageContaining("already been used");
        invitation.setStatus(InvitationStatus.REVOKED);
        assertThatThrownBy(() -> service.preview("tok")).hasMessageContaining("withdrawn");
    }

    @Test
    void acceptSetsThePasswordAndActivatesLoginAndMembership() {
        var user = invitedUser();
        var invitation = pending(user, "tok", LocalDateTime.now(), LocalDateTime.now().plusHours(40));

        service.accept("tok", "Password1!", true);

        assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(user.getPassword()).isEqualTo("hash:Password1!");
        assertThat(user.isEmailVerified()).isTrue();
        assertThat(user.getTermsAcceptedAt()).isNotNull();
        assertThat(invitation.getStatus()).isEqualTo(InvitationStatus.ACCEPTED);
        verify(membershipService).setStatus(user, MembershipStatus.ACTIVE);
        verify(events).publishEvent(new InvitationAcceptedEvent(user.getId(), tenant, "ravi@x.local"));
        verify(events).publishEvent(any(AccountActivatedEvent.class));
    }

    @Test
    void acceptNeedsTheTermsAccepted() {
        var user = invitedUser();
        pending(user, "tok", LocalDateTime.now(), LocalDateTime.now().plusHours(40));
        assertThatThrownBy(() -> service.accept("tok", "Password1!", false)).isInstanceOf(IllegalArgumentException.class);
        assertThat(user.getStatus()).isEqualTo(UserStatus.INVITED);
    }

    @Test
    void acceptIsRefusedWhenTheLoginIsNoLongerInvited() {
        var user = invitedUser();
        pending(user, "tok", LocalDateTime.now(), LocalDateTime.now().plusHours(40));
        user.setStatus(UserStatus.DEACTIVATED);
        assertThatThrownBy(() -> service.accept("tok", "Password1!", true))
                .isInstanceOf(LinkUnavailableException.class);
    }

    @Test
    void acceptForSeedUsesThePendingInvitation() {
        var user = invitedUser();
        pending(user, "tok", LocalDateTime.now(), LocalDateTime.now().plusHours(40));
        service.acceptForSeed(user.getId(), "Password1!");
        assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
    }
}
