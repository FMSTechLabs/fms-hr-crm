package com.fms.hr_crm.auth.dto;

import com.fms.hr_crm.auth.entity.LoginEvent;

import java.time.LocalDateTime;

public record LoginEventResponse(LocalDateTime at, String outcome, String ipAddress, String userAgent) {

    public static LoginEventResponse from(LoginEvent event) {
        return new LoginEventResponse(event.getCreatedAt(), event.getOutcome().name(), event.getIpAddress(),
                event.getUserAgent());
    }
}
