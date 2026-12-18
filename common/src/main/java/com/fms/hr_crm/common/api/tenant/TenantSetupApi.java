package com.fms.hr_crm.common.api.tenant;

import java.util.UUID;

/**
 * Fills a new tenant's own schema with its starting data (implemented in the tenant module). Used by platform when
 * it provisions a tenant.
 */
public interface TenantSetupApi {

    /** Creates the company settings from what the customer entered, unless they exist already. Safe to call again. */
    void applyDefaults(TenantDefaults defaults);

    /**
     * @param timezone an IANA zone such as Asia/Kolkata; null keeps the default (UTC)
     * @param currency an ISO 4217 code such as INR; null keeps the default (USD)
     */
    record TenantDefaults(UUID tenantId, String companyName, String timezone, String currency) {}
}
