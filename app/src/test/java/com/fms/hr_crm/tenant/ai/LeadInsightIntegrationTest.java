package com.fms.hr_crm.tenant.ai;

import com.fms.hr_crm.common.tenant.TenantContext;
import com.fms.hr_crm.support.TestAccess;
import com.fms.hr_crm.tenant.model.entity.Lead;
import com.fms.hr_crm.tenant.repository.LeadRepository;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** AI lead scoring end to end, with the Claude API mocked by WireMock (no live calls). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestAccess.class)
class LeadInsightIntegrationTest {

    private static final WireMockServer CLAUDE = new WireMockServer(options().dynamicPort());

    static {
        CLAUDE.start();
    }

    @DynamicPropertySource
    static void ai(DynamicPropertyRegistry registry) {
        registry.add("app.ai.enabled", () -> "true");
        registry.add("app.ai.api-key", () -> "test-key");
        registry.add("app.ai.base-url", CLAUDE::baseUrl);
    }

    @AfterAll
    static void stop() {
        CLAUDE.stop();
    }

    @Autowired private MockMvc mvc;
    @Autowired private LeadRepository leads;
    @Autowired private TestAccess access;

    private UUID tenant;

    @BeforeEach
    void setUp() {
        tenant = access.newTenant();
        CLAUDE.resetAll();
        CLAUDE.stubFor(post(urlPathEqualTo("/v1/messages")).willReturn(aResponse().withHeader("Content-Type", "application/json")
                .withBody("""
                        {"id":"msg_1","type":"message","role":"assistant","model":"claude-opus-5-5",
                         "content":[{"type":"text","text":"{\\"score\\":74,\\"label\\":\\"HOT\\",\\"reason\\":\\"Named a budget and area.\\",\\"next_action\\":\\"Share two 2BHK options in Wakad\\",\\"follow_up_in_days\\":1}"}],
                         "stop_reason":"end_turn","stop_sequence":null,"usage":{"input_tokens":300,"output_tokens":80}}
                        """)));
    }

    @Test
    void anAgentAsksForAScoreAndItArrivesOnTheLead() throws Exception {
        var login = access.tenantUser("SALES_AGENT", tenant);
        var leadId = TenantContext.callAs(tenant, () -> leads.save(Lead.builder().tenantId(tenant).firstName("Priya")
                .phone("98765 43210").email("priya@example.in").assignedAgentId(login.userId())
                .notes("Wants a 2BHK in Wakad, budget 80L").build()).getId());

        mvc.perform(get("/api/tenant/agent/leads/ai-insight/available").header("Authorization", login.bearer()))
                .andExpect(jsonPath("$.available").value(true));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/tenant/agent/leads/" + leadId + "/ai-insight").header("Authorization", login.bearer()))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.aiInsight.status").value("QUEUED"));

        String status = "QUEUED";
        String body = "";
        for (int i = 0; i < 50 && "QUEUED".equals(status); i++) {
            Thread.sleep(100);
            body = mvc.perform(get("/api/tenant/agent/leads/" + leadId).header("Authorization", login.bearer()))
                    .andReturn().getResponse().getContentAsString();
            status = JsonPath.read(body, "$.aiInsight.status");
        }
        org.assertj.core.api.Assertions.assertThat(status).isEqualTo("DONE");
        org.assertj.core.api.Assertions.assertThat((Integer) JsonPath.read(body, "$.aiInsight.score")).isEqualTo(74);
        org.assertj.core.api.Assertions.assertThat((String) JsonPath.read(body, "$.aiInsight.nextAction")).contains("Wakad");
        CLAUDE.verify(postRequestedFor(urlPathEqualTo("/v1/messages")).withRequestBody(containing("budget 80L")));
        org.assertj.core.api.Assertions.assertThat(CLAUDE.getAllServeEvents().get(0).getRequest().getBodyAsString())
                .doesNotContain("Priya", "9876543210", "priya@example.in");

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/tenant/agent/leads/" + leadId + "/ai-insight").header("Authorization", login.bearer()))
                .andExpect(status().isConflict());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/tenant/viewer/leads/" + leadId + "/ai-insight")
                        .header("Authorization", access.bearer("TENANT_VIEWER", tenant)))
                .andExpect(status().isForbidden());
    }
}
