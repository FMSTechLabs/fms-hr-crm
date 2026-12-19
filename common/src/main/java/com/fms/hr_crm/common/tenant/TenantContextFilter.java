package com.fms.hr_crm.common.tenant;

import com.fms.hr_crm.common.security.VerifiedToken;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Makes the signed-in tenant user's tenant the {@link TenantContext} for the rest of the request. Runs after the
 * security filters, and only trusts the {@link VerifiedToken} they stored on the request, so the tenant always comes
 * from a checked token with a live session, never from a header, path or body. Platform users get no tenant.
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE)
@Slf4j
public class TenantContextFilter extends OncePerRequestFilter {

    private static final String TENANT_USER = "TENANT";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var token = request.getAttribute(VerifiedToken.REQUEST_ATTRIBUTE) instanceof VerifiedToken t ? t : null;
        if (token == null || token.tenantId() == null || !TENANT_USER.equals(token.userType())) {
            chain.doFilter(request, response);
            return;
        }
        try {
            TenantContext.callAs(token.tenantId(), () -> {
                try {
                    chain.doFilter(request, response);
                } catch (IOException | ServletException e) {
                    throw new FilterFailure(e);
                }
                return null;
            });
        } catch (FilterFailure failure) {
            failure.rethrow();
        }
    }

    /** Carries a checked exception out of the tenant scope. */
    private static final class FilterFailure extends RuntimeException {
        private FilterFailure(Exception cause) {
            super(cause);
        }

        void rethrow() throws IOException, ServletException {
            if (getCause() instanceof IOException io) throw io;
            throw (ServletException) getCause();
        }
    }
}
