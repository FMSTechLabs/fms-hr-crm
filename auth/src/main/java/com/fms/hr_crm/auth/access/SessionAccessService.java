package com.fms.hr_crm.auth.access;

import com.fms.hr_crm.auth.entity.TenantMembership;
import com.fms.hr_crm.auth.entity.User;
import com.fms.hr_crm.auth.entity.UserStatus;
import com.fms.hr_crm.auth.repository.TenantMembershipRepository;
import com.fms.hr_crm.auth.repository.UserRepository;
import com.fms.hr_crm.auth.service.SessionService;
import com.fms.hr_crm.common.api.platform.TenantDirectoryApi;
import com.fms.hr_crm.common.event.TenantStatusChangedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.UUID;

/**
 * Decides, per request, whether a session still grants access: session open, user ACTIVE, membership ACTIVE,
 * tenant ACTIVE or TRIAL. Anything unknown (missing session, user, membership or tenant) means no access.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SessionAccessService {

    private static final Set<String> USABLE_TENANT_STATUSES = Set.of("ACTIVE", "TRIAL");

    private final SessionService sessionService;
    private final UserRepository userRepository;
    private final TenantMembershipRepository membershipRepository;
    private final TenantDirectoryApi tenantDirectoryApi;
    private final SessionAccessCache cache;

    @Transactional(readOnly = true)
    public boolean isAccessAllowed(UUID sessionId) {
        return cache.get(sessionId).orElseGet(() -> decide(sessionId));
    }

    @EventListener
    public void onTenantStatusChanged(TenantStatusChangedEvent event) {
        cache.evictTenant(event.tenantId());
    }

    private boolean decide(UUID sessionId) {
        var session = sessionService.findActive(sessionId).orElse(null);
        if (session == null) {
            cache.put(sessionId, false, null, null);
            return false;
        }
        var user = userRepository.findById(session.getUserId()).orElse(null);
        var membership = session.getMembershipId() == null ? null
                : membershipRepository.findById(session.getMembershipId()).orElse(null);
        // a session works in the tenant of its membership, which may not be the one the account points to now
        var tenantId = membership != null ? membership.getTenantId() : null;
        boolean allowed = user != null && user.getStatus() == UserStatus.ACTIVE
                && (session.getMembershipId() == null || (membership != null && membership.isActive()))
                && tenantAllows(tenantId, session.getUserId());
        cache.put(sessionId, allowed, session.getUserId(), tenantId);
        if (!allowed) {
            log.info("Session {} of user {} no longer grants access", sessionId, session.getUserId());
        }
        return allowed;
    }

    private boolean tenantAllows(UUID tenantId, UUID userId) {
        if (tenantId == null) {
            return true;
        }
        try {
            return USABLE_TENANT_STATUSES.contains(tenantDirectoryApi.getTenantStatus(tenantId).status());
        } catch (RuntimeException e) {
            log.warn("Tenant {} of user {} could not be checked: {}", tenantId, userId, e.getMessage());
            return false;
        }
    }
}
