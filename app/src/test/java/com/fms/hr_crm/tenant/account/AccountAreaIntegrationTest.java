package com.fms.hr_crm.tenant.account;

import com.fasterxml.jackson.databind.JsonNode;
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
import org.springframework.test.web.servlet.ResultActions;

import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The customer's account area, and the platform team handling the requests raised there. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Import(TestAccess.class)
class AccountAreaIntegrationTest {

    private static final String ACCOUNT = "/api/tenant/account";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired TestAccess access;

    private UUID tenant;
    private String owner;
    private String admin;
    private String agent;

    @BeforeEach
    void setUp() {
        tenant = access.newTenant();
        owner = access.bearer("TENANT_OWNER", tenant);
        admin = access.bearer("TENANT_ADMIN", tenant);
        agent = access.bearer("SALES_AGENT", tenant);
    }

    @Test
    void theOverviewShowsTheSubscriptionAndRealUsageToThoseWhoSeeBilling() throws Exception {
        mockMvc.perform(post("/api/tenant/agent/leads").header("Authorization", agent)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("firstName", "L", "phone", "1"))))
                .andExpect(status().isCreated());

        mockMvc.perform(get(ACCOUNT + "/overview").header("Authorization", owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subscription.plan").value("ENTERPRISE"))
                .andExpect(jsonPath("$.subscription.status").value("ACTIVE"))
                .andExpect(jsonPath("$.leads").value(1))
                .andExpect(jsonPath("$.aiCallMinutesThisMonth").value(0));
        mockMvc.perform(get(ACCOUNT + "/overview").header("Authorization", access.bearer("FINANCE_USER", tenant)))
                .andExpect(status().isOk());
        mockMvc.perform(get(ACCOUNT + "/overview").header("Authorization", agent)).andExpect(status().isForbidden());
    }

    @Test
    void managersOfTheAccountChooseNotificationsAndOthersOnlyRead() throws Exception {
        mockMvc.perform(get(ACCOUNT + "/notification-settings").header("Authorization", agent))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.leadAssigned").value(true));
        var choice = Map.of("leadAssigned", false, "appointmentReminders", true, "taskDue", true,
                "dailySummary", true, "billingAlerts", true, "billingEmail", "bills@acme.local");
        mockMvc.perform(put(ACCOUNT + "/notification-settings").header("Authorization", agent)
                        .contentType(MediaType.APPLICATION_JSON).content(json(choice)))
                .andExpect(status().isForbidden());
        mockMvc.perform(put(ACCOUNT + "/notification-settings").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(json(choice)))
                .andExpect(status().isOk());
        mockMvc.perform(get(ACCOUNT + "/notification-settings").header("Authorization", owner))
                .andExpect(jsonPath("$.leadAssigned").value(false))
                .andExpect(jsonPath("$.billingEmail").value("bills@acme.local"));
        mockMvc.perform(get(ACCOUNT + "/audit").header("Authorization", owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].action", hasItem("NOTIFICATION_SETTINGS_UPDATED")));
        mockMvc.perform(get(ACCOUNT + "/audit").header("Authorization", agent)).andExpect(status().isForbidden());
    }

    @Test
    void requestsGoToThePlatformTeamAndOnlyOwnersMayExportOrClose() throws Exception {
        mockMvc.perform(post(ACCOUNT + "/requests").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("type", "SUPPORT", "subject", "Import help", "message", "CSV?"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"));
        mockMvc.perform(post(ACCOUNT + "/requests").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("type", "DATA_EXPORT"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(ACCOUNT + "/requests").header("Authorization", agent)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("type", "SUPPORT", "subject", "x"))))
                .andExpect(status().isForbidden());

        var cancellation = read(mockMvc.perform(post(ACCOUNT + "/requests").header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("type", "CANCELLATION"))))
                .andExpect(status().isCreated()));
        mockMvc.perform(post(ACCOUNT + "/requests").header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("type", "CANCELLATION"))))
                .andExpect(status().isConflict());

        // another agency cannot touch it
        var otherOwner = access.bearer("TENANT_OWNER", access.newTenant());
        mockMvc.perform(post(ACCOUNT + "/requests/" + cancellation.get("id").asText() + "/withdraw")
                        .header("Authorization", otherOwner))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(ACCOUNT + "/requests/" + cancellation.get("id").asText() + "/withdraw")
                        .header("Authorization", owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WITHDRAWN"));

        // the platform team sees the open support request and resolves it
        var staff = access.platformUser("PLATFORM_SUPPORT").bearer();
        var open = read(mockMvc.perform(get("/api/platform/account-requests").header("Authorization", staff))
                .andExpect(status().isOk()));
        String supportId = null;
        for (var r : open.get("content")) {
            if (r.get("tenantId").asText().equals(tenant.toString())) supportId = r.get("id").asText();
        }
        org.assertj.core.api.Assertions.assertThat(supportId).isNotNull();
        mockMvc.perform(put("/api/platform/account-requests/" + supportId).header("Authorization", staff)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "RESOLVED", "resolutionNote", "Use the CSV template"))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/platform/account-requests").header("Authorization",
                        access.platformUser("PLATFORM_VIEWER").bearer()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get(ACCOUNT + "/requests").header("Authorization", owner))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[*].resolutionNote", hasItem("Use the CSV template")));
        mockMvc.perform(get(ACCOUNT + "/audit").header("Authorization", owner))
                .andExpect(jsonPath("$[*].action", hasItem("ACCOUNT_REQUEST_CREATED")))
                .andExpect(jsonPath("$[*].action", hasItem("ACCOUNT_REQUEST_UPDATED")));
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private JsonNode read(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }
}
