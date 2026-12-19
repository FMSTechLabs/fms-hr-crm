package com.fms.hr_crm.auth.login;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fms.hr_crm.auth.entity.RefreshToken;
import com.fms.hr_crm.auth.repository.RefreshTokenRepository;
import com.fms.hr_crm.auth.repository.UserRepository;
import com.fms.hr_crm.auth.token.SecureTokens;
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

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Step 2.4: hashed refresh tokens and theft detection, my sessions, sign out everywhere, history, lockout. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Import({TestAccess.class, InvitationInbox.class})
class SessionSecurityIntegrationTest {

    private static final String PASSWORD = "Mango1234x";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired TestAccess access;
    @Autowired InvitationInbox inbox;
    @Autowired RefreshTokenRepository refreshTokens;
    @Autowired UserRepository users;
    @Autowired SecureTokens secureTokens;

    private String email;

    @BeforeEach
    void anActiveTenantUser() throws Exception {
        var admin = access.bearer("TENANT_ADMIN", access.newTenant());
        email = "user-" + UUID.randomUUID() + "@sessions.local";
        mockMvc.perform(post("/api/tenant/admin/users").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("firstName", "Ravi", "lastName", "A", "email", email, "role", "AGENT"))))
                .andExpect(status().isCreated());
        inbox.accept(email, PASSWORD);
    }

    @Test
    void refreshTokensAreStoredHashedAndRotate() throws Exception {
        var first = signIn();
        var raw = first.get("refreshToken").asText();
        assertThat(refreshTokens.findByTokenHash(secureTokens.hash(raw))).isPresent();
        assertThat(refreshTokens.findAll()).extracting(RefreshToken::getTokenHash).doesNotContain(raw);

        var second = refresh(raw).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(second).get("refreshToken").asText()).isNotEqualTo(raw);
        refresh(raw).andExpect(status().isBadRequest());     // just replaced: refused, session kept
        refresh(objectMapper.readTree(second).get("refreshToken").asText()).andExpect(status().isOk());
    }

    @Test
    void aStolenRefreshTokenEndsTheSession() throws Exception {
        var login = signIn();
        var raw = login.get("refreshToken").asText();
        var next = objectMapper.readTree(refresh(raw).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        // pretend the first token was replaced long ago, then comes back
        var old = refreshTokens.findByTokenHash(secureTokens.hash(raw)).orElseThrow();
        old.setReplacedAt(LocalDateTime.now().minusMinutes(10));
        refreshTokens.save(old);

        refresh(raw).andExpect(status().isForbidden());
        refresh(next.get("refreshToken").asText()).andExpect(status().is4xxClientError());
        mockMvc.perform(get("/auth/sessions").header("Authorization", bearer(next)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void usersSeeAndEndTheirOwnSessions() throws Exception {
        var laptop = signIn();
        var phone = signIn();

        var list = objectMapper.readTree(mockMvc.perform(get("/auth/sessions").header("Authorization", bearer(laptop)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(list).hasSize(2);
        String phoneSession = null;
        for (var session : list) {
            if (!session.get("current").asBoolean()) phoneSession = session.get("id").asText();
        }

        mockMvc.perform(delete("/auth/sessions/" + phoneSession).header("Authorization", bearer(laptop)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/auth/sessions").header("Authorization", bearer(phone)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/auth/sessions/" + UUID.randomUUID()).header("Authorization", bearer(laptop)))
                .andExpect(status().isNotFound());

        var tablet = signIn();
        mockMvc.perform(post("/auth/sessions/revoke-others").header("Authorization", bearer(laptop)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/auth/sessions").header("Authorization", bearer(tablet))).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/auth/sessions").header("Authorization", bearer(laptop)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(post("/auth/logout-all").header("Authorization", bearer(laptop)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/auth/sessions").header("Authorization", bearer(laptop))).andExpect(status().isUnauthorized());
    }

    @Test
    void repeatedWrongPasswordsLockTheAccountForAWhile() throws Exception {
        for (int i = 0; i < 5; i++) {
            login("Wrong1234x").andExpect(status().isUnauthorized());
        }
        login(PASSWORD).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("Try again in")));

        var user = users.findByEmail(email).orElseThrow();
        user.setLockedUntil(LocalDateTime.now().minusSeconds(1));      // the lock runs out
        users.save(user);
        var session = signIn();

        var history = objectMapper.readTree(mockMvc.perform(get("/auth/login-history").header("Authorization", bearer(session)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(history.get(0).get("outcome").asText()).isEqualTo("SUCCESS");
        assertThat(history.toString()).contains("LOCKED_OUT").contains("WRONG_PASSWORD");
    }

    // ── helpers ──

    private JsonNode signIn() throws Exception {
        return objectMapper.readTree(login(PASSWORD).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private ResultActions login(String password) throws Exception {
        return mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("username", email, "password", password))));
    }

    private ResultActions refresh(String token) throws Exception {
        return mockMvc.perform(post("/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("refreshToken", token))));
    }

    private static String bearer(JsonNode login) {
        return "Bearer " + login.get("accessToken").asText();
    }

    private String json(Map<String, ?> body) throws Exception {
        return objectMapper.writeValueAsString(body);
    }
}
