package com.fms.hr_crm.auth.login;

import com.fms.hr_crm.auth.dto.MembershipInfo;
import com.fms.hr_crm.auth.entity.TenantMembership;
import com.fms.hr_crm.auth.entity.User;
import com.fms.hr_crm.auth.entity.UserType;
import com.fms.hr_crm.auth.service.MembershipService;
import com.fms.hr_crm.common.api.platform.TenantDirectoryApi;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.DisabledException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Which organisation a sign-in works in. A person can belong to several; the account points to the one they used
 * last, and sign-in falls back to another of theirs when that one is blocked.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TenantSelectionService {

    private final MembershipService memberships;
    private final TenantDirectoryApi tenantDirectory;

    /**
     * The membership a sign-in opens: the current one when it and its tenant are usable, otherwise another active
     * membership in a usable tenant, which becomes current. Empty for platform staff.
     *
     * @throws DisabledException when no membership can be used (the message is about the current one). Runs in the
     *         sign-in transaction, not its own: a refusal must not mark that one for rollback
     */
    public Optional<TenantMembership> chooseForSignIn(User user) {
        if (user.getUserType() != UserType.TENANT || user.getTenantId() == null) {
            return Optional.empty();
        }
        // no exceptions from here until the end: a refused inner call would spoil the sign-in transaction
        var current = memberships.ensureForUser(user);
        var problem = problemWith(user.getTenantId(), current.orElse(null));
        if (problem == null) {
            return current;
        }
        for (var other : memberships.active(user.getId())) {
            if (!other.getTenantId().equals(user.getTenantId()) && problemWith(other.getTenantId(), other) == null) {
                memberships.makeCurrent(user, other);
                log.info("{} signed in to tenant {} instead: {}", user.getEmail(), other.getTenantId(), problem);
                return Optional.of(other);
            }
        }
        log.warn("Sign-in refused for {}: {}", user.getEmail(), problem);
        throw new DisabledException(problem);
    }

    /** Why this membership can't be used now, or null when it can. */
    private String problemWith(UUID tenantId, TenantMembership membership) {
        try {
            assertTenantUsable(tenantId, null);
        } catch (DisabledException e) {
            return e.getMessage();
        }
        if (membership != null && !membership.isActive()) {
            return "Your access to this organisation is " + membership.getStatus().name().toLowerCase();
        }
        return null;
    }

    /** The organisations the user may work in now. Empty for platform staff. */
    public List<MembershipInfo> list(User user, UUID currentTenantId) {
        if (user.getUserType() != UserType.TENANT) {
            return List.of();
        }
        return memberships.active(user.getId()).stream()
                .map(m -> new MembershipInfo(m.getTenantId(), tenantName(m.getTenantId()), m.getRole().name(),
                        m.getTenantId().equals(currentTenantId)))
                .toList();
    }

    /**
     * Asks the platform module whether the tenant is still active. A failed lookup lets the user in, so a problem on
     * the platform side does not lock everyone out.
     *
     * @throws DisabledException when the tenant is SUSPENDED or INACTIVE
     */
    public void assertTenantUsable(UUID tenantId, String email) {
        try {
            var status = tenantDirectory.getTenantStatus(tenantId);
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
            log.error("Could not verify the status of tenant {}: {}", tenantId, ex.getMessage());
        }
    }

    private String tenantName(UUID tenantId) {
        try {
            return tenantDirectory.getTenantStatus(tenantId).name();
        } catch (RuntimeException e) {
            log.debug("No name for tenant {}: {}", tenantId, e.getMessage());
            return null;
        }
    }
}
