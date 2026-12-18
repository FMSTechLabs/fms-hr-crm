package com.fms.hr_crm.auth.dto;

import java.util.UUID;

/** One organisation the user can work in; {@code current} marks the one the session is in. */
public record MembershipInfo(UUID tenantId, String tenantName, String role, boolean current) {}
