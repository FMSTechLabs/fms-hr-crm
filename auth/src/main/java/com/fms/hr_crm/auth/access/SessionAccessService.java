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
        boolean allowed = user != null && user.getStatus() == UserStatus.ACTIVE
                && membershipAllows(session.getMembershipId())
                && tenantAllows(user);
        cache.put(sessionId, allowed, session.getUserId(), user == null ? null : user.getTenantId());
        if (!allowed) {
            log.info("Session {} of user {} no longer grants access", sessionId, session.getUserId());
        }
        return allowed;
    }

    private boolean membershipAllows(UUID membershipId) {
        return membershipId == null || membershipRepository.findById(membershipId).map(TenantMembership::isActive).orElse(false);
    }

    private boolean tenantAllows(User user) {
        if (user.getTenantId() == null) {
            return true;
        }
        try {
            return USABLE_TENANT_STATUSES.contains(tenantDirectoryApi.getTenantStatus(user.getTenantId()).status());
        } catch (RuntimeException e) {
            log.warn("Tenant {} of user {} could not be checked: {}", user.getTenantId(), user.getEmail(), e.getMessage());
            return false;
        }
    }
}
