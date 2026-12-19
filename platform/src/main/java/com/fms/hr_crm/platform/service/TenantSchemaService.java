package com.fms.hr_crm.platform.service;

import com.fms.hr_crm.common.api.tenant.TenantSchemaApi;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Gives a new tenant its own database schema with all tenant tables, through the tenant module that owns them.
 * Idempotent, so retries are safe.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TenantSchemaService {

    private final TenantSchemaApi tenantSchemaApi;

    public void createSchema(UUID tenantId) {
        log.info("Provisioning the schema of tenant {}", tenantId);
        tenantSchemaApi.provisionSchema(tenantId);
    }
}
