package com.fms.hr_crm.auth.dto;

import java.util.UUID;

/** Body of a successful POST /auth/register. */
public record RegisterResponse(UUID userId) {}
