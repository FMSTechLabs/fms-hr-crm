package com.fms.hr_crm.platform.registration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fms.hr_crm.support.InvitationInbox;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Scenario A of the requirements, end to end with the sandbox mailbox: a customer picks a plan, registers their
 * agency, activates the owner account from the email, signs in, sees their dashboard and manages company settings.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Import(InvitationInbox.class)
class CustomerRegistrationIntegrationTest {

    private static final String PASSWORD = "Mango1234x";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired InvitationInbox inbox;

    private final String suffix = UUID.randomUUID().toString().substring(0, 8);
    private final String email = "owner-" + suffix + "@signup.local";
    private final String company = "Signup Homes " + suffix;

    private Map<String, Object> form(String key) {
        var form = new HashMap<String, Object>();
        form.put("registrationKey", key);
        form.put("companyName", company);
        form.put("firstName", "Olga");
        form.put("lastName", "Owner");
        form.put("email", email);
        form.put("phone", "+91 98765 43210");
        form.put("country", "India");
        form.put("timezone", "Asia/Kolkata");
        form.put("currency", "INR");
        form.put("plan", "PROFESSIONAL");
        form.put("acceptTerms", true);
        return form;
    }

    @Test
    void aCustomerRegistersActivatesSignsInAndManagesTheirAgency() throws Exception {
        // 1–2: the public website lists the plans
        mockMvc.perform(get("/api/public/plans"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[1].code").value("PROFESSIONAL"))
                .andExpect(jsonPath("$[1].selfService").value(true))
                .andExpect(jsonPath("$[2].selfService").value(false));

        // 3–9: registering creates and provisions the tenant, and the activation email goes out
        var key = "reg-" + UUID.randomUUID();
        mockMvc.perform(post("/api/public/register").contentType(MediaType.APPLICATION_JSON).content(json(form(key))))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("READY"))
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.trialDays").value(14));
        var invitation = inbox.invitation(email);
        assertThat(invitation.activation()).isTrue();
        assertThat(invitation.workspaceName()).isEqualTo(company);

        // the same form submitted again is the same registration, not a second agency
        mockMvc.perform(post("/api/public/register").contentType(MediaType.APPLICATION_JSON).content(json(form(key))))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("READY"));
        mockMvc.perform(get("/api/public/registrations/" + key))
                .andExpect(jsonPath("$.companyName").value(company));

        // 10: the owner activates the account from the link
        mockMvc.perform(post("/auth/invitations/accept").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("token", invitation.token(), "password", PASSWORD, "acceptTerms", true))))
                .andExpect(status().is2xxSuccessful());

        // 11: and signs in as the owner of a trial agency
        var login = read(mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("username", email, "password", PASSWORD))))
                .andExpect(status().isOk()));
        assertThat(login.get("user").get("role").asText()).isEqualTo("TENANT_OWNER");
        assertThat(login.get("user").get("emailVerified").asBoolean()).isTrue();
        var owner = "Bearer " + login.get("accessToken").asText();

        // 12: their dashboard
        mockMvc.perform(get("/api/tenant/admin/dashboard").header("Authorization", owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalLeads").value(0));

        // 13: company settings start from what they entered, and they can change them
        mockMvc.perform(get("/api/tenant/admin/settings").header("Authorization", owner))
                .andExpect(jsonPath("$.companyName").value(company))
                .andExpect(jsonPath("$.timezone").value("Asia/Kolkata"))
                .andExpect(jsonPath("$.currency").value("INR"));
        mockMvc.perform(put("/api/tenant/admin/settings").header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("currency", "USD"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currency").value("USD"));
    }

    @Test
    void aTakenNameAPlanSoldByUsAndMissingTermsAreRefused() throws Exception {
        mockMvc.perform(post("/api/public/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json(form("reg-" + UUID.randomUUID()))))
                .andExpect(status().isAccepted());

        var sameName = form("reg-" + UUID.randomUUID());
        sameName.put("email", "other-" + suffix + "@signup.local");
        mockMvc.perform(post("/api/public/register").contentType(MediaType.APPLICATION_JSON).content(json(sameName)))
                .andExpect(status().isConflict());

        var enterprise = form("reg-" + UUID.randomUUID());
        enterprise.put("companyName", "Other " + suffix);
        enterprise.put("plan", "ENTERPRISE");
        mockMvc.perform(post("/api/public/register").contentType(MediaType.APPLICATION_JSON).content(json(enterprise)))
                .andExpect(status().isBadRequest());

        var noTerms = form("reg-" + UUID.randomUUID());
        noTerms.put("companyName", "Third " + suffix);
        noTerms.put("acceptTerms", false);
        mockMvc.perform(post("/api/public/register").contentType(MediaType.APPLICATION_JSON).content(json(noTerms)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void theHoneypotLooksLikeSuccessButCreatesNothing() throws Exception {
        var key = "reg-" + UUID.randomUUID();
        var bot = form(key);
        bot.put("website", "http://spam.example");
        mockMvc.perform(post("/api/public/register").contentType(MediaType.APPLICATION_JSON).content(json(bot)))
                .andExpect(status().isAccepted());
        mockMvc.perform(get("/api/public/registrations/" + key)).andExpect(status().isBadRequest());
    }

    @Test
    void otherPublicPathsAreClosed() throws Exception {
        mockMvc.perform(get("/api/public/anything")).andExpect(status().isForbidden());
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private JsonNode read(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }
}
