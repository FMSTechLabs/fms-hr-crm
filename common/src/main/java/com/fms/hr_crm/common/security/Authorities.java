package com.fms.hr_crm.common.security;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** Spring authorities for a signed-in user: {@code ROLE_<role>} plus one authority per permission. */
public final class Authorities {

    private Authorities() {
    }

    public static List<GrantedAuthority> of(String role, Collection<Permission> permissions) {
        var authorities = new ArrayList<GrantedAuthority>(permissions.size() + 1);
        authorities.add(new SimpleGrantedAuthority("ROLE_" + role));
        permissions.forEach(permission -> authorities.add(new SimpleGrantedAuthority(permission.name())));
        return authorities;
    }

    /** With the role's default permissions. */
    public static List<GrantedAuthority> forRole(String role) {
        return of(role, RolePermissions.of(role));
    }
}
