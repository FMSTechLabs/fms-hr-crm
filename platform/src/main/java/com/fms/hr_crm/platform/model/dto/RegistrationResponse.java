package com.fms.hr_crm.platform.model.dto;

/**
 * What the sign-up page shows after a registration. Never carries internal provisioning errors.
 *
 * @param status SETTING_UP while the account is being created, READY once the activation email is on its way,
 *               DELAYED when setting up needs our team (the customer is told we will email them)
 * @param email  where the activation email goes
 */
public record RegistrationResponse(String status, String companyName, String email, int trialDays) {
}
