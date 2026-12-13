package com.fms.hr_crm.common.api.auth;

import java.util.UUID;

/** Returned by {@link UserAccountApi#registerUser}: the id of the newly created auth user. */
public record RegisterUserResponse(UUID userId) {}
