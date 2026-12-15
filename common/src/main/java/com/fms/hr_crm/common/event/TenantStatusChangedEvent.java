package com.fms.hr_crm.common.event;

import java.util.UUID;

/**
 * Published by the platform module after a tenant's status changes (activated, suspended, deactivated),
 * so modules that cache tenant access can drop what they know about that tenant.
 */
public record TenantStatusChangedEvent(UUID tenantId, String newStatus) {}
