package com.fms.hr_crm.platform.model.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

/**
 * Retry of a failed provisioning. {@code adminEmail} is optional and only used while the first admin has not been
 * invited yet: it replaces an address that was rejected, for example because it is already in use.
 */
public record RetryProvisioningRequest(
        @Email String adminEmail
) {}
