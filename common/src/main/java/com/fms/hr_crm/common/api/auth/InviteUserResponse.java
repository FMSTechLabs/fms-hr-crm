package com.fms.hr_crm.common.api.auth;

import java.time.LocalDateTime;
import java.util.UUID;

/** The invited login's auth user id and when the invitation link stops working. */
public record InviteUserResponse(UUID userId, LocalDateTime expiresAt) {}
