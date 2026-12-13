package com.fms.hr_crm.platform.util;

import com.fms.hr_crm.platform.model.entity.Tenant;
import com.fms.hr_crm.platform.repository.TenantRepository;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Shared utility used by all tenant-related services.
 * Avoids duplicating {@code findById + orElseThrow} across every service class.
 */
@Component
public class TenantHelper {

    private final TenantRepository tenantRepository;

    public TenantHelper(TenantRepository tenantRepository) {
        this.tenantRepository = tenantRepository;
    }

    /** Loads a tenant by id or throws {@link IllegalArgumentException} if not found. */
    public Tenant findOrThrow(UUID id) {
        return tenantRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Tenant not found: " + id));
    }
}
