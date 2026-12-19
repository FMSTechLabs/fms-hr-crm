package com.fms.hr_crm.auth.dto;

import jakarta.validation.constraints.NotBlank;

/** The token from an emailed link. Sent in the body, never in a URL, so it stays out of access logs. */
public record TokenRequest(@NotBlank String token) {}
