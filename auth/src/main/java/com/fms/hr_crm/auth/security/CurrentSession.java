package com.fms.hr_crm.auth.security;

import com.fms.hr_crm.common.security.VerifiedToken;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;

/** The verified access token of the signed-in caller, which {@link JwtAuthFilter} keeps as the details. */
public final class CurrentSession {

    private CurrentSession() {
    }

    public static VerifiedToken of(Authentication authentication) {
        if (authentication != null && authentication.getDetails() instanceof VerifiedToken token) {
            return token;
        }
        throw new AuthenticationCredentialsNotFoundException("Not signed in");
    }
}
