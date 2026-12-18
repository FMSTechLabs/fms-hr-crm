package com.fms.hr_crm.platform.model.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

/**
 * Retry of a failed provisioning. Both fields are optional and only used while the first admin's login has not been
 * created: {@code adminPassword} is then required (it is never stored), and {@code adminEmail} replaces an address
 * that was rejected, for example because it is already in use.
 */
public record RetryProvisioningRequest(
        @Email String adminEmail,
        @Size(min = 8) String adminPassword
) {}
