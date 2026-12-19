package com.fms.hr_crm.tenant.reports;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fms.hr_crm.support.TestAccess;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Reports as tables and as CSV / Excel downloads, with the permission checks. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Import(TestAccess.class)
class ReportsIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired TestAccess access;

    private UUID tenant;
    private String admin;

    @BeforeEach
    void aTenantWithLeads() throws Exception {
        tenant = access.newTenant();
        admin = access.bearer("TENANT_ADMIN", tenant);
        for (var source : new String[] {"Website", "Website", "Referral"}) {
            mockMvc.perform(post("/api/tenant/agent/leads").header("Authorization", admin)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("firstName", "L", "source", source))))
                    .andExpect(status().isCreated());
        }
    }

    @Test
    void reportsShowRealNumbersAndDownloadAsCsvAndExcel() throws Exception {
        var today = LocalDate.now().toString();
        mockMvc.perform(get("/api/tenant/admin/reports").header("Authorization", admin))
                .andExpect(jsonPath("$.length()").value(5));
        mockMvc.perform(get("/api/tenant/admin/reports/lead-sources").param("from", today).param("to", today)
                        .header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows[0][0]").value("Website"))
                .andExpect(jsonPath("$.rows[0][1]").value(2))
                .andExpect(jsonPath("$.rows[1][0]").value("Referral"));
        mockMvc.perform(get("/api/tenant/admin/reports/pipeline").header("Authorization", admin))
                .andExpect(jsonPath("$.rows[7][1]").value(3));

        var csv = mockMvc.perform(get("/api/tenant/admin/reports/lead-sources/export").param("format", "csv")
                        .header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("lead-sources-")))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(csv).contains("Source,Leads,Won,Conversion %").contains("Website,2,0,0.0");

        var xlsx = mockMvc.perform(get("/api/tenant/admin/reports/deals/export").param("format", "xlsx")
                        .header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", org.hamcrest.Matchers.startsWith("application/vnd.openxmlformats")))
                .andReturn().getResponse().getContentAsByteArray();
        try (var zip = new ZipInputStream(new ByteArrayInputStream(xlsx))) {
            assertThat(zip.getNextEntry()).isNotNull();
        }

        mockMvc.perform(get("/api/tenant/admin/reports/deals/export").param("format", "pdf").header("Authorization", admin))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/tenant/admin/reports/nope").header("Authorization", admin))
                .andExpect(status().isBadRequest());
    }

    @Test
    void viewingAndExportingNeedTheirPermissions() throws Exception {
        var agent = access.bearer("SALES_AGENT", tenant);      // REPORTS_VIEW, no REPORTS_EXPORT
        var finance = access.bearer("FINANCE_USER", tenant);   // both
        mockMvc.perform(get("/api/tenant/admin/reports/pipeline").header("Authorization", agent))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows[7][1]").value(0)); // an agent sees only their own leads
        mockMvc.perform(get("/api/tenant/admin/reports/pipeline/export").header("Authorization", agent))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/tenant/admin/reports/deals/export").header("Authorization", finance))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/tenant/admin/reports")).andExpect(status().isUnauthorized());
    }
}
