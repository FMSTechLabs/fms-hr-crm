package com.fms.hr_crm.platform.api;

import com.fms.hr_crm.common.api.platform.TenantDirectoryApi;
import com.fms.hr_crm.common.api.platform.TenantLicenseResponse;
import com.fms.hr_crm.common.api.platform.TenantStatusResponse;
import com.fms.hr_crm.platform.util.TenantHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import com.fms.hr_crm.platform.model.entity.TenantStatus;
import com.fms.hr_crm.platform.repository.TenantRepository;

import java.util.List;
import java.util.UUID;

/**
 * In-process implementation of {@link TenantDirectoryApi}: tenant status for the auth module's
 * login check and licence limits for the tenant module's "add user" check.
 * <p>
 * Deliberately not {@code @Transactional}: an unknown tenant throws outside any transaction
 * boundary, so it cannot mark the caller's transaction (for example the login) rollback-only.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TenantDirectoryApiAdapter implements TenantDirectoryApi {

    private final TenantHelper tenantHelper;
    private final TenantRepository tenantRepository;

    @Override
    public TenantStatusResponse getTenantStatus(UUID tenantId) {
        log.debug("Module call: status of tenant {}", tenantId);
        var tenant = tenantHelper.findOrThrow(tenantId);
        return new TenantStatusResponse(tenant.getId(), tenant.getStatus().name(), tenant.getName());
    }

    @Override
    public TenantLicenseResponse getTenantLicense(UUID tenantId) {
        log.debug("Module call: licence of tenant {}", tenantId);
        var tenant = tenantHelper.findOrThrow(tenantId);
        return new TenantLicenseResponse(tenant.getId(), tenant.getMaxRecruiters(), tenant.getMaxViewers());
    }

    @Override
    public List<UUID> listTenantIds() {
        return tenantRepository.findAllIds();
    }

    @Override
    public List<UUID> listActiveTenantIds() {
        return tenantRepository.findIdsByStatusIn(List.of(TenantStatus.ACTIVE, TenantStatus.TRIAL));
    }
}
