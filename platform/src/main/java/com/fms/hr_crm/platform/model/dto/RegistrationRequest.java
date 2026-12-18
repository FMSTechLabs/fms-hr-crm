package com.fms.hr_crm.platform.model.dto;

import com.fms.hr_crm.platform.model.entity.TenantPlan;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * A customer registering their agency on the public sign-up page. No password: the owner chooses it from the
 * activation email, which also confirms the address.
 *
 * @param registrationKey random key the page creates once per form, so a repeated submit returns the same registration
 * @param website         honeypot: hidden from people, so only bots fill it in
 */
public record RegistrationRequest(
        @NotBlank @Size(min = 16, max = 64) @Pattern(regexp = "[A-Za-z0-9-]+") String registrationKey,
        @NotBlank @Size(max = 120) String companyName,
        @NotBlank @Size(max = 100) String firstName,
        @NotBlank @Size(max = 100) String lastName,
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @Size(max = 30) @Pattern(regexp = "[+0-9 ()-]{6,30}", message = "is not a phone number") String phone,
        @NotBlank @Size(max = 60) String country,
        @NotBlank @Size(max = 64) String timezone,
        @NotBlank @Size(min = 3, max = 3) String currency,
        @NotNull TenantPlan plan,
        @AssertTrue(message = "must be accepted") boolean acceptTerms,
        String website
) {
    @Override
    public String toString() {
        return "RegistrationRequest[company=" + companyName + ", plan=" + plan + ", country=" + country + "]";
    }
}
