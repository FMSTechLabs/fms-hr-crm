package com.fms.hr_crm.auth.dto;

public record LoginResponse(
        String accessToken,
        String refreshToken,
        long expiresIn,
        boolean mustChangePassword,
        UserInfo user,
        /* every organisation the user can work in; more than one means the app offers a picker */
        java.util.List<MembershipInfo> memberships
) {}
