package com.fms.hr_crm.common.api.auth;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.util.UUID;

/**
 * Request to change whether a login may be used. Passed to {@link UserAccountApi#setUserStatus}.
 *
 * @param userId the auth user id (the {@code userId} in the user's JWT)
 * @param status ACTIVE, SUSPENDED or INACTIVE
 */
public record SetUserStatusRequest(
        @NotNull UUID userId,
        @NotNull @Pattern(regexp = "ACTIVE|SUSPENDED|INACTIVE") String status
) {}
