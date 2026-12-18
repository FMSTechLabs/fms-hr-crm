package com.fms.hr_crm.auth.dto;

import jakarta.validation.constraints.NotBlank;

/** The token from the invitation link. Sent in the body, never in a URL, so it stays out of access logs. */
public record InvitationTokenRequest(@NotBlank String token) {}
