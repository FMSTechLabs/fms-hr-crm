package com.fms.hr_crm.tenant.exception;

/**
 * A CRM record that does not exist in the current tenant (which includes every other tenant's records). Answered with
 * 404. Extends {@link IllegalArgumentException} so existing callers that catch that keep working.
 */
public class ResourceNotFoundException extends IllegalArgumentException {

    public ResourceNotFoundException(String what, Object id) {
        super(what + " not found: " + id);
    }
}
