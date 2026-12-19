package com.fms.hr_crm.tenant.model.enums;

/**
 * A person's status in this tenant; mirrors the login status (see auth {@code UserStatus}).
 * <ul>
 *   <li>INVITED: invitation sent, not accepted yet; becomes ACTIVE when the person accepts it.</li>
 *   <li>ACTIVE: can sign in and work.</li>
 *   <li>SUSPENDED: blocked for now; reversible.</li>
 *   <li>DEACTIVATED: has left the organisation; reversible, records stay.</li>
 *   <li>DELETED: removed for good. The profile is anonymised and hidden from lists; records that point to it stay.</li>
 * </ul>
 */
public enum UserStatus {
    INVITED,
    ACTIVE,
    SUSPENDED,
    DEACTIVATED,
    DELETED
}
