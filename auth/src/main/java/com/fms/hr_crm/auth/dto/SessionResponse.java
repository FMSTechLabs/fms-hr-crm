package com.fms.hr_crm.auth.dto;

import com.fms.hr_crm.auth.entity.UserSession;

import java.time.LocalDateTime;
import java.util.UUID;

/** One signed-in device; {@code current} marks the one making the request. */
public record SessionResponse(UUID id, LocalDateTime createdAt, LocalDateTime lastUsedAt, LocalDateTime expiresAt,
                              String ipAddress, String userAgent, boolean current) {

    public static SessionResponse from(UserSession session, UUID currentSessionId) {
        return new SessionResponse(session.getId(), session.getCreatedAt(), session.getLastUsedAt(),
                session.getExpiresAt(), session.getIpAddress(), session.getUserAgent(),
                session.getId().equals(currentSessionId));
    }
}
