package com.fms.hr_crm.common.event;

import java.util.UUID;

/**
 * Something a tenant's own people did that belongs in its audit history (users invited, roles changed, settings
 * updated). Published by the tenant module; the platform module records it.
 *
 * @param action short code such as USER_INVITED
 */
public record TenantAuditEvent(UUID tenantId, String actorEmail, String action, String details) {}
