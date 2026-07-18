package com.fms.hr_crm.auth.dto;

public record LoginResponse(
        String accessToken,
        String refreshToken,
        long expiresIn,
        boolean mustChangePassword,
        UserInfo user
) {}
