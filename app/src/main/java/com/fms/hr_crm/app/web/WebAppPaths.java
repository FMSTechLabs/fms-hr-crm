package com.fms.hr_crm.app.web;

import java.util.List;

/**
 * Which request paths belong to the backend and which to the React web app when both are served by this app
 * (the single-container image). The web app never uses these prefixes for its own pages.
 */
public final class WebAppPaths {

    static final List<String> BACKEND_PREFIXES =
            List.of("/api/", "/auth/", "/actuator", "/v3/api-docs", "/swagger-ui", "/h2-console", "/error");

    private WebAppPaths() {
    }

    /** True for a path the backend owns, e.g. {@code /api/tenant/leads}; false for a web app page or file. */
    public static boolean isBackendPath(String path) {
        String p = path == null || path.isEmpty() ? "/" : path;
        return BACKEND_PREFIXES.stream().anyMatch(prefix -> p.startsWith(prefix) || p.equals(stripSlash(prefix)));
    }

    private static String stripSlash(String prefix) {
        return prefix.endsWith("/") ? prefix.substring(0, prefix.length() - 1) : prefix;
    }
}
