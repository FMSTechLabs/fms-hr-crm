package com.fms.hr_crm.auth.password;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fms.hr_crm.auth.repository.UserRepository;
import com.fms.hr_crm.support.InvitationInbox;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Step 2.2: forgot/reset password without account enumeration, password rules, change password, email verification. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Import({TestAccess.class, InvitationInbox.class})
class PasswordRecoveryIntegrationTest {

    private static final String FIRST = "First1234x";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired TestAccess access;
    @Autowired InvitationInbox inbox;
    @Autowired UserRepository users;

    private String email;

    @BeforeEach
    void anActiveTenantUser() throws Exception {
        var tenant = access.newTenant();
        var admin = access.bearer("TENANT_ADMIN", tenant);
        email = "user-" + UUID.randomUUID() + "@recovery.local";
        mockMvc.perform(post("/api/tenant/admin/users").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("firstName", "Ravi", "lastName", "A", "email", email, "role", "AGENT"))))
                .andExpect(status().isCreated());
        inbox.accept(email, FIRST);
    }

    @Test
    void aForgottenPasswordIsResetFromTheEmailedLink() throws Exception {
        var oldSession = bearer(FIRST);

        forgot(email).andExpect(status().isAccepted());
        var token = inbox.linkToken(email, AccountEmailEvent.Kind.PASSWORD_RESET);

        reset(token, "weak").andExpect(status().isBadRequest());
        reset(token, FIRST).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("not used recently")));
        reset(token, "Second1234x").andExpect(status().isNoContent());

        login(FIRST).andExpect(status().isUnauthorized());
        login("Second1234x").andExpect(status().isOk());
        // every session ended with the reset
        mockMvc.perform(get("/api/tenant/agent/leads").header("Authorization", oldSession))
                .andExpect(status().isUnauthorized());
        // single use
        reset(token, "Third1234x").andExpect(status().isGone());
    }

    @Test
    void forgotPasswordAnswersTheSameForUnknownAddresses() throws Exception {
        var unknown = "nobody-" + UUID.randomUUID() + "@recovery.local";
        forgot(unknown).andExpect(status().isAccepted());
        assertThat(inbox.hasLink(unknown, AccountEmailEvent.Kind.PASSWORD_RESET)).isFalse();
        reset("made-up", "Second1234x").andExpect(status().isGone());
    }

    @Test
    void forgotPasswordIsLimitedPerHour() throws Exception {
        for (int i = 0; i < 3; i++) {
            forgot(email).andExpect(status().isAccepted());
        }
        var third = inbox.linkToken(email, AccountEmailEvent.Kind.PASSWORD_RESET);
        forgot(email).andExpect(status().isAccepted());
        assertThat(inbox.linkToken(email, AccountEmailEvent.Kind.PASSWORD_RESET)).isEqualTo(third);
    }

    @Test
    void changingThePasswordChecksTheRulesAndEndsSessions() throws Exception {
        var session = bearer(FIRST);
        change(session, "wrong-pass1", "Second1234x").andExpect(status().isUnauthorized());
        change(session, FIRST, "password123").andExpect(status().isBadRequest());
        change(session, FIRST, "Second1234x").andExpect(status().isOk());

        mockMvc.perform(get("/api/tenant/agent/leads").header("Authorization", session))
                .andExpect(status().isUnauthorized());
        var next = bearer("Second1234x");
        change(next, "Second1234x", FIRST).andExpect(status().isBadRequest());   // was used recently
    }

    @Test
    void anEmailAddressIsVerifiedFromTheLink() throws Exception {
        var user = users.findByEmail(email).orElseThrow();
        user.setEmailVerified(false);
        users.save(user);
        var session = bearer(FIRST);

        mockMvc.perform(post("/auth/email/verification").header("Authorization", session))
                .andExpect(status().isAccepted());
        var token = inbox.linkToken(email, AccountEmailEvent.Kind.EMAIL_VERIFICATION);
        mockMvc.perform(post("/auth/email/verify").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("token", token))))
                .andExpect(status().isNoContent());

        assertThat(users.findByEmail(email).orElseThrow().isEmailVerified()).isTrue();
        mockMvc.perform(post("/auth/email/verification").header("Authorization", session))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/auth/email/verification")).andExpect(status().isUnauthorized());
    }

    // ── helpers ──

    private ResultActions forgot(String address) throws Exception {
        return mockMvc.perform(post("/auth/password/forgot").contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("email", address))));
    }

    private ResultActions reset(String token, String password) throws Exception {
        return mockMvc.perform(post("/auth/password/reset").contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("token", token, "newPassword", password))));
    }

    private ResultActions change(String bearer, String current, String next) throws Exception {
        return mockMvc.perform(post("/auth/change-password").header("Authorization", bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("currentPassword", current, "newPassword", next))));
    }

    private ResultActions login(String password) throws Exception {
        return mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("username", email, "password", password))));
    }

    private String bearer(String password) throws Exception {
        var body = login(password).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + objectMapper.readTree(body).get("accessToken").asText();
    }

    private String json(Map<String, ?> body) throws Exception {
        return objectMapper.writeValueAsString(body);
    }
}
