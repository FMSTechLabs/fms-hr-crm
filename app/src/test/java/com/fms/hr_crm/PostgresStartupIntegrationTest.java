package com.fms.hr_crm;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fms.hr_crm.support.PostgresTestContainer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The app starts on PostgreSQL the way it does on Neon: every module's Liquibase changelog runs in its own schema,
 * Hibernate validates the entities against the result, and a user can log in and read tenant data.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("pgtest")
@Import(PostgresTestContainer.class)
class PostgresStartupIntegrationTest {

    // Test-only seed credentials from DataInitializer
    private static final String OWNER_EMAIL = "owner@hrcrm.local";
    private static final String OWNER_PASSWORD = "Owner123!";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired JdbcTemplate jdbc;

    @Test
    void everyModuleSchemaIsCreatedByLiquibase() {
        var schemas = jdbc.queryForList(
                "select schema_name from information_schema.schemata where schema_name in ('auth','platform','tenant','no_tenant','tenant_template')",
                String.class);
        // no_tenant is the empty fallback schema, tenant_template the empty reference copy of the tenant tables
        assertThat(schemas).containsExactlyInAnyOrder("auth", "platform", "tenant", "no_tenant", "tenant_template");
    }

    @Test
    void healthIsUpAndPlatformOwnerCanLogInAndListTenants() throws Exception {
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));

        var body = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("username", OWNER_EMAIL, "password", OWNER_PASSWORD))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        var token = "Bearer " + objectMapper.readTree(body).get("accessToken").asText();

        mockMvc.perform(get("/api/platform/tenants").header("Authorization", token)).andExpect(status().isOk());
    }
}
