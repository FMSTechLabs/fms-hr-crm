package com.fms.hr_crm.platform.controller;

import com.fms.hr_crm.platform.model.entity.Tenant;
import com.fms.hr_crm.platform.model.entity.TenantPlan;
import com.fms.hr_crm.platform.repository.TenantRepository;
import com.fms.hr_crm.common.api.platform.TenantDirectoryApi;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import com.fms.hr_crm.support.TestAccess;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Import(TestAccess.class)
class PlatformSecurityIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired TenantRepository tenantRepository;
    @Autowired TenantDirectoryApi tenantDirectoryApi;
    @Autowired TestAccess access;

    private String token(String role, String userType, UUID tenantId) {
        return "PLATFORM".equals(userType) ? access.platformUser(role).bearer() : access.bearer(role, tenantId);
    }

    @Test
    void noTokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/platform/tenants")).andExpect(status().isUnauthorized());
    }

    @Test
    void tenantUserCannotReadPlatformApi() throws Exception {
        mockMvc.perform(get("/api/platform/tenants").header("Authorization", token("TENANT_ADMIN", "TENANT", access.newTenant())))
                .andExpect(status().isForbidden());
    }

    @Test
    void platformAdminCanReadPlatformApi() throws Exception {
        mockMvc.perform(get("/api/platform/tenants").header("Authorization", token("PLATFORM_ADMIN", "PLATFORM", null)))
                .andExpect(status().isOk());
    }

    @Test
    void platformViewerCanReadButNotChange() throws Exception {
        var viewer = token("PLATFORM_VIEWER", "PLATFORM", null);
        mockMvc.perform(get("/api/platform/dashboard").header("Authorization", viewer)).andExpect(status().isOk());
        mockMvc.perform(put("/api/platform/tenants/" + UUID.randomUUID() + "/suspend").header("Authorization", viewer))
                .andExpect(status().isForbidden());
    }

    @Test
    void tenantDirectoryReturnsLicenceLimits() {
        var tenant = new Tenant();
        tenant.setName("Licence Test " + UUID.randomUUID());
        tenant.setPlan(TenantPlan.STARTER);
        tenant.setAdminEmail("admin@licence.local");
        tenant.setMaxRecruiters(3);
        tenant = tenantRepository.save(tenant);

        var licence = tenantDirectoryApi.getTenantLicense(tenant.getId());

        assertThat(licence.maxRecruiters()).isEqualTo(3);
        assertThat(licence.maxViewers()).isNull();
    }
}
