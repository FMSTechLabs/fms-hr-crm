package com.fms.hr_crm.app.web;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class WebAppPathsTest {

    @Test
    void backendPrefixesAreRecognised() {
        assertThat(WebAppPaths.isBackendPath("/api/tenant/leads")).isTrue();
        assertThat(WebAppPaths.isBackendPath("/auth/login")).isTrue();
        assertThat(WebAppPaths.isBackendPath("/actuator/health/readiness")).isTrue();
        assertThat(WebAppPaths.isBackendPath("/actuator")).isTrue();
        assertThat(WebAppPaths.isBackendPath("/v3/api-docs/1-auth")).isTrue();
        assertThat(WebAppPaths.isBackendPath("/error")).isTrue();
    }

    @Test
    void webAppPagesAreNotBackendPaths() {
        assertThat(WebAppPaths.isBackendPath("/")).isFalse();
        assertThat(WebAppPaths.isBackendPath("")).isFalse();
        assertThat(WebAppPaths.isBackendPath(null)).isFalse();
        assertThat(WebAppPaths.isBackendPath("/login")).isFalse();
        assertThat(WebAppPaths.isBackendPath("/tenant/leads/42")).isFalse();
        assertThat(WebAppPaths.isBackendPath("/accept-invitation")).isFalse();
        assertThat(WebAppPaths.isBackendPath("/apis-explained")).isFalse();
        assertThat(WebAppPaths.isBackendPath("/authors")).isFalse();
    }
}
