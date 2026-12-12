package com.fms.hr_crm.common.client.auth;

import java.util.UUID;

/** Returned by POST /auth/register: the id of the newly created auth user. */
public record RegisterUserResponse(UUID userId) {}
