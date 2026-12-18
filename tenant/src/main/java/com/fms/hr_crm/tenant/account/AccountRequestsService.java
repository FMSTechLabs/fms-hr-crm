package com.fms.hr_crm.tenant.account;

import com.fms.hr_crm.common.api.platform.TenantAccountApi;
import com.fms.hr_crm.common.api.platform.TenantAccountApi.AccountRequestView;
import com.fms.hr_crm.common.api.platform.TenantAccountApi.AuditEntry;
import com.fms.hr_crm.common.model.UserRole;
import com.fms.hr_crm.tenant.model.dto.account.CreateAccountRequest;
import com.fms.hr_crm.tenant.security.TenantUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * The agency's requests to the platform team and its audit history. Anyone with account access may ask for support;
 * only an owner may ask for a data export or to close the account.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AccountRequestsService {

    private static final Set<String> OWNER_ONLY = Set.of("DATA_EXPORT", "CANCELLATION");

    private final TenantAccountApi tenantAccountApi;

    public List<AccountRequestView> list(UUID tenantId) {
        return tenantAccountApi.requests(tenantId);
    }

    public AccountRequestView create(TenantUser user, CreateAccountRequest request) {
        var type = request.type().trim().toUpperCase(Locale.ROOT);
        if (OWNER_ONLY.contains(type) && !isOwner(user)) {
            throw new AccessDeniedException("Only an owner can ask for a data export or to close the account");
        }
        log.info("{} raises a {} request for tenant {}", user.getEmail(), type, user.getTenantId());
        return tenantAccountApi.createRequest(user.getTenantId(), user.getEmail(), type, request.subject(),
                request.message());
    }

    public AccountRequestView withdraw(TenantUser user, UUID requestId) {
        log.info("{} withdraws request {} of tenant {}", user.getEmail(), requestId, user.getTenantId());
        return tenantAccountApi.withdrawRequest(user.getTenantId(), requestId, user.getEmail());
    }

    public List<AuditEntry> auditHistory(UUID tenantId, int page, int size) {
        return tenantAccountApi.auditHistory(tenantId, page, size);
    }

    private static boolean isOwner(TenantUser user) {
        return UserRole.TENANT_OWNER.name().equals(user.getRole());
    }
}
