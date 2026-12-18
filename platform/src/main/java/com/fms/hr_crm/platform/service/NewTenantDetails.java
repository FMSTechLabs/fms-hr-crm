package com.fms.hr_crm.platform.service;

import com.fms.hr_crm.platform.model.entity.Tenant;

import java.util.function.Consumer;

/**
 * How a new tenant is set up, besides its {@code CreateTenantRequest}.
 *
 * @param createdBy       a platform admin's email, or {@code self-sign-up}
 * @param registrationKey the sign-up page's key (null from the back office)
 * @param timezone        starting company time zone, or null for the default
 * @param currency        starting company currency, or null for the default
 * @param setup           more settings on the tenant row before it is first saved (plan limits, trial, contact)
 */
public record NewTenantDetails(String createdBy, String registrationKey, String timezone, String currency,
                               Consumer<Tenant> setup) {

    /** A tenant a platform admin creates in the back office; {@code setup} gives it its plan's limits. */
    public static NewTenantDetails backOffice(String actor, Consumer<Tenant> setup) {
        return new NewTenantDetails(actor, null, null, null, setup);
    }
}
