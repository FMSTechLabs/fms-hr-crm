package com.fms.hr_crm.platform.plan;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fms.hr_crm.support.TestAccess;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Plans as data: platform staff add and edit plans, and the public pricing page follows. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Import(TestAccess.class)
class PlanAdminIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired TestAccess access;

    private Map<String, Object> plan(String code, boolean active) {
        var body = new HashMap<String, Object>();
        body.put("code", code);
        body.put("name", "Gold " + code);
        body.put("monthlyPrice", 4999);
        body.put("annualPrice", 49990);
        body.put("currency", "INR");
        body.put("trialDays", 7);
        body.put("maxRecruiters", 40);
        body.put("supportLevel", "PRIORITY");
        body.put("selfService", true);
        body.put("active", active);
        body.put("sortOrder", 25);
        body.put("featureFlags", List.of("CRM", "AI_CALLING"));
        body.put("features", List.of("Everything in Professional"));
        return body;
    }

    @Test
    void seededPlansAreOfferedWithTheirLimits() throws Exception {
        mockMvc.perform(get("/api/public/plans"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("STARTER"))
                .andExpect(jsonPath("$[0].maxRecruiters").value(3))
                .andExpect(jsonPath("$[1].featureFlags", hasItem("AI_CALLING")))
                .andExpect(jsonPath("$[2].monthlyPrice").doesNotExist());
    }

    @Test
    void adminAddsAPlanThatAppearsOnPricingAndRetiresIt() throws Exception {
        var code = "G" + UUID.randomUUID().toString().substring(0, 6).toUpperCase().replace('-', '_');
        var admin = access.platformUser("PLATFORM_ADMIN").bearer();
        var created = mockMvc.perform(post("/api/platform/plans").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(plan(code, true))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.trialDays").value(7))
                .andReturn().getResponse().getContentAsString();
        var id = objectMapper.readTree(created).get("id").asText();

        mockMvc.perform(get("/api/public/plans")).andExpect(jsonPath("$[*].code", hasItem(code)));
        mockMvc.perform(post("/api/platform/plans").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(plan(code, true))))
                .andExpect(status().isConflict());

        mockMvc.perform(put("/api/platform/plans/" + id).header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(plan(code, false))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/public/plans")).andExpect(jsonPath("$[*].code", not(hasItem(code))));
        mockMvc.perform(get("/api/platform/plans").header("Authorization", admin))
                .andExpect(jsonPath("$[*].code", hasItem(code)));
    }

    @Test
    void onlyStaffWhoManageSubscriptionsEditPlans() throws Exception {
        var viewer = access.platformUser("PLATFORM_VIEWER").bearer();
        mockMvc.perform(post("/api/platform/plans").header("Authorization", viewer)
                        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(plan("NOPE", true))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/platform/plans")).andExpect(status().isUnauthorized());
    }
}
