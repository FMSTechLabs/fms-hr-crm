package com.fms.hr_crm.platform.model.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Platform staff move a customer's request on. @param status IN_PROGRESS or RESOLVED */
public record HandleAccountRequest(@NotBlank String status, @Size(max = 2000) String resolutionNote) {}
