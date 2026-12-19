package com.fms.hr_crm.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Accepts an invitation: the new password and consent to the terms of service and privacy policy. */
public record AcceptInvitationRequest(
        @NotBlank String token,
        /* not needed when the person already has an account */
        @Size(min = 8, max = 128, message = "Password must be 8 to 128 characters") String password,
        boolean acceptTerms) {

    @Override
    public String toString() {
        return "AcceptInvitationRequest[token=***, password=***, acceptTerms=" + acceptTerms + "]";
    }
}
