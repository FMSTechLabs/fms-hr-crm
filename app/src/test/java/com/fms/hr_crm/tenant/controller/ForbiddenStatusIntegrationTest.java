package com.fms.hr_crm.tenant.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import com.fms.hr_crm.support.TestAccess;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs on a real port: a wrong-role request must answer 403, not 401
 * (Tomcat re-dispatches errors to /error, which MockMvc does not do).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("h2")
@Import(TestAccess.class)
class ForbiddenStatusIntegrationTest {

    @LocalServerPort int port;
    @Autowired TestAccess access;

    @Test
    void agentCallingAdminApiGets403() throws Exception {
        var bearer = access.bearer("TENANT_AGENT", access.newTenant());
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/tenant/admin/users"))
                .header("Authorization", bearer).GET().build();
        var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.discarding());
        assertThat(response.statusCode()).isEqualTo(403);
    }
}
