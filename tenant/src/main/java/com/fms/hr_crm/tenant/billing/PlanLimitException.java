package com.fms.hr_crm.tenant.billing;

/** The tenant's plan does not include this, or its limit is used up. Answered with 402 and a message to upgrade. */
public class PlanLimitException extends RuntimeException {

    public PlanLimitException(String message) {
        super(message);
    }
}
