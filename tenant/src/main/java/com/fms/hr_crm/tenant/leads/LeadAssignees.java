package com.fms.hr_crm.tenant.leads;

import com.fms.hr_crm.tenant.model.enums.UserStatus;
import com.fms.hr_crm.tenant.repository.TenantUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Checks that leads are given only to colleagues of this organisation who can still sign in. */
@Component
@RequiredArgsConstructor
public class LeadAssignees {

    private final TenantUserRepository users;

    /** {@code authUserId} is the sign-in id that CRM records store as assignee. */
    public void requireActive(UUID tenantId, UUID authUserId) {
        if (!isActive(tenantId, authUserId)) {
            throw new IllegalArgumentException("Leads can only be given to an active colleague");
        }
    }

    public boolean isActive(UUID tenantId, UUID authUserId) {
        if (authUserId == null) {
            return false;
        }
        var user = users.findByAuthUserIdAndTenantId(authUserId, tenantId).orElse(null);
        return user != null && user.getStatus() != UserStatus.DELETED && user.getStatus() != UserStatus.DEACTIVATED;
    }
}
