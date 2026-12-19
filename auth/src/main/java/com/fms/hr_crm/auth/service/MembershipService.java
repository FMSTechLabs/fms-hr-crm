package com.fms.hr_crm.auth.service;

import com.fms.hr_crm.auth.access.SessionAccessCache;
import com.fms.hr_crm.auth.entity.MembershipStatus;
import com.fms.hr_crm.auth.entity.TenantMembership;
import com.fms.hr_crm.auth.entity.User;
import com.fms.hr_crm.auth.entity.UserType;
import com.fms.hr_crm.auth.repository.TenantMembershipRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.DisabledException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Tenant memberships: which tenant an identity belongs to, with which role, and whether it may be used.
 * Today every tenant user has exactly one membership (their {@code users.tenant_id}); the model already allows several.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class MembershipService {

    private final TenantMembershipRepository membershipRepository;
    private final SessionAccessCache accessCache;
    private final com.fms.hr_crm.auth.repository.UserRepository userRepository;

    /**
     * Returns the membership of a tenant user in their tenant, creating it if it does not exist yet
     * (users created before memberships existed). Platform users have none.
     */
    @Transactional
    public Optional<TenantMembership> ensureForUser(User user) {
        if (user.getUserType() != UserType.TENANT || user.getTenantId() == null) {
            return Optional.empty();
        }
        return Optional.of(membershipRepository.findByUserIdAndTenantId(user.getId(), user.getTenantId())
                .orElseGet(() -> create(user)));
    }

    /** The user's membership, which must be ACTIVE; otherwise sign-in is refused. Empty for platform users. */
    @Transactional
    public Optional<TenantMembership> requireActive(User user) {
        var membership = ensureForUser(user);
        membership.filter(m -> !m.isActive()).ifPresent(m -> {
            log.warn("Sign-in refused: membership of {} in tenant {} is {}", user.getEmail(), m.getTenantId(), m.getStatus());
            throw new DisabledException("Your access to this organisation is " + m.getStatus().name().toLowerCase());
        });
        return membership;
    }

    /** Sets the membership status of a tenant user in their tenant; does nothing for platform users. */
    @Transactional
    public void setStatus(User user, MembershipStatus status) {
        ensureForUser(user).ifPresent(membership -> {
            if (membership.getStatus() == status) {
                return;
            }
            membership.setStatus(status);
            if (status == MembershipStatus.ACTIVE && membership.getActivatedAt() == null) {
                membership.setActivatedAt(LocalDateTime.now());
            }
            membershipRepository.save(membership);
            accessCache.evictUser(user.getId());
            log.info("Membership of {} in tenant {} is now {}", user.getEmail(), membership.getTenantId(), status);
        });
    }

    public Optional<TenantMembership> find(UUID userId, UUID tenantId) {
        return membershipRepository.findByUserIdAndTenantId(userId, tenantId);
    }

    /** Every organisation the user may sign in to now, oldest membership first. */
    public List<TenantMembership> active(UUID userId) {
        return membershipRepository.findAllByUserId(userId).stream()
                .filter(TenantMembership::isActive)
                .sorted(java.util.Comparator.comparing(TenantMembership::getCreatedAt))
                .toList();
    }

    /** True when the user also belongs (or is invited, or suspended) somewhere other than this tenant. */
    public boolean hasOtherMemberships(UUID userId, UUID tenantId) {
        return membershipRepository.findAllByUserId(userId).stream()
                .anyMatch(m -> !m.getTenantId().equals(tenantId) && m.getStatus() != MembershipStatus.DEACTIVATED);
    }

    /** The membership a session belongs to, which must be ACTIVE. Not transactional: a refusal must not spoil the caller's. */
    public TenantMembership requireActive(UUID membershipId) {
        var membership = membershipRepository.findById(membershipId)
                .orElseThrow(() -> new DisabledException("Your access to this organisation has ended"));
        if (!membership.isActive()) {
            throw new DisabledException("Your access to this organisation is " + membership.getStatus().name().toLowerCase());
        }
        return membership;
    }

    /** Makes this membership the one the user's account points to (used to sign in next time). */
    @Transactional
    public void makeCurrent(User user, TenantMembership membership) {
        if (membership.getTenantId().equals(user.getTenantId()) && membership.getRole() == user.getRole()) {
            return;
        }
        user.setTenantId(membership.getTenantId());
        user.setRole(membership.getRole());
        userRepository.save(user);
        log.info("{} now works in tenant {} as {}", user.getEmail(), membership.getTenantId(), membership.getRole());
    }

    /** Changes one membership's status. */
    @Transactional
    public void setStatus(TenantMembership membership, MembershipStatus status) {
        if (membership.getStatus() == status) {
            return;
        }
        membership.setStatus(status);
        if (status == MembershipStatus.ACTIVE && membership.getActivatedAt() == null) {
            membership.setActivatedAt(LocalDateTime.now());
        }
        membershipRepository.save(membership);
        accessCache.evictUser(membership.getUserId());
        log.info("Membership {} in tenant {} is now {}", membership.getId(), membership.getTenantId(), status);
    }

    /** Changes one membership's role. */
    @Transactional
    public void setRole(TenantMembership membership, com.fms.hr_crm.common.model.UserRole role) {
        membership.setRole(role);
        membershipRepository.save(membership);
        accessCache.evictUser(membership.getUserId());
    }

    /** An invitation to one more organisation for someone who already has an account. */
    @Transactional
    public TenantMembership invite(User user, UUID tenantId, com.fms.hr_crm.common.model.UserRole role) {
        var membership = find(user.getId(), tenantId).orElseGet(TenantMembership::new);
        if (membership.getId() != null && membership.getStatus() != MembershipStatus.DEACTIVATED) {
            throw new IllegalStateException(user.getEmail() + " is already a member of this organisation");
        }
        membership.setUserId(user.getId());
        membership.setTenantId(tenantId);
        membership.setRole(role);
        membership.setStatus(MembershipStatus.INVITED);
        var saved = membershipRepository.save(membership);
        log.info("Membership invitation for {} in tenant {} as {}", user.getEmail(), tenantId, role);
        return saved;
    }

    public void delete(TenantMembership membership) {
        membershipRepository.delete(membership);
        accessCache.evictUser(membership.getUserId());
    }

    /** Keeps the membership's role in step with the user's role. */
    public void setRole(User user, com.fms.hr_crm.common.model.UserRole role) {
        ensureForUser(user).filter(membership -> membership.getRole() != role).ifPresent(membership -> {
            membership.setRole(role);
            membershipRepository.save(membership);
            accessCache.evictUser(user.getId());
            log.info("Role of {} in tenant {} is now {}", user.getEmail(), membership.getTenantId(), role);
        });
    }

    private TenantMembership create(User user) {
        var membership = new TenantMembership();
        membership.setUserId(user.getId());
        membership.setTenantId(user.getTenantId());
        membership.setRole(user.getRole());
        membership.setStatus(MembershipStatus.fromUserStatus(user.getStatus()));
        if (membership.isActive()) {
            membership.setActivatedAt(LocalDateTime.now());
        }
        var saved = membershipRepository.save(membership);
        log.info("Membership created for {} in tenant {} as {} ({})",
                user.getEmail(), user.getTenantId(), user.getRole(), saved.getStatus());
        return saved;
    }
}
