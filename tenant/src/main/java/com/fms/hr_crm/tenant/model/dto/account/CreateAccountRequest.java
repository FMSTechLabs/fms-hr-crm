package com.fms.hr_crm.tenant.model.dto.account;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** @param type SUPPORT, DATA_EXPORT or CANCELLATION */
public record CreateAccountRequest(@NotBlank String type, @Size(max = 200) String subject,
                                   @Size(max = 4000) String message) {}
