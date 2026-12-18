package com.fms.hr_crm.auth.invitation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fms.hr_crm.auth.entity.InvitationStatus;
import com.fms.hr_crm.auth.repository.UserInvitationRepository;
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

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Step 2.1: an admin invites someone, they accept from the emailed link, and only then can they sign in. */
@SpringBootTest(properties = "app.invitations.resend-cooldown=0s")
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Import({TestAccess.class, InvitationInbox.class})
class InvitationFlowIntegrationTest {

    private static final String PASSWORD = "Chosen123!";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired TestAccess access;
    @Autowired InvitationInbox inbox;
    @Autowired UserInvitationRepository invitations;
    @Autowired UserRepository users;

    private UUID tenant;
    private String admin;
    private String email;

    @BeforeEach
    void tenantWithAnAdmin() {
        tenant = access.newTenant();
        admin = access.bearer("TENANT_ADMIN", tenant);
        email = "invitee-" + UUID.randomUUID() + "@invite.local";
    }

    @Test
    void anInvitedUserActivatesTheirAccountFromTheLink() throws Exception {
        var userId = invite(email).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("INVITED"))
                .andReturn().getResponse().getContentAsString();
        var profileId = objectMapper.readTree(userId).get("id").asText();
        login(email, PASSWORD).andExpect(status().isUnauthorized());   // no password yet: the answer reveals nothing

        var token = inbox.token(email);
        mockMvc.perform(post("/auth/invitations/preview").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("token", token))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.role").value("TENANT_AGENT"))
                .andExpect(jsonPath("$.workspaceName").isNotEmpty());

        accept(token, PASSWORD, false).andExpect(status().isBadRequest());
        accept(token, "short", true).andExpect(status().isBadRequest());
        accept(token, PASSWORD, true).andExpect(status().isNoContent());

        login(email, PASSWORD).andExpect(status().isOk());
        mockMvc.perform(get("/api/tenant/admin/users/" + profileId).header("Authorization", admin))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        var user = users.findByEmail(email).orElseThrow();
        assertThat(user.isEmailVerified()).isTrue();
        assertThat(user.getTermsAcceptedAt()).isNotNull();

        // single use
        accept(token, "Another123!", true).andExpect(status().isGone());
        login(email, "Another123!").andExpect(status().isUnauthorized());
    }

    @Test
    void theSameEmailCannotBeInvitedTwice() throws Exception {
        invite(email).andExpect(status().isCreated());
        invite(email).andExpect(status().isConflict());
    }

    @Test
    void resendReplacesTheLink() throws Exception {
        var profileId = id(invite(email));
        var first = inbox.token(email);

        mockMvc.perform(post("/api/tenant/admin/users/" + profileId + "/invitation/resend").header("Authorization", admin))
                .andExpect(status().isNoContent());

        var second = inbox.token(email);
        assertThat(second).isNotEqualTo(first);
        accept(first, PASSWORD, true).andExpect(status().isGone());
        accept(second, PASSWORD, true).andExpect(status().isNoContent());
        // nothing left to resend once accepted
        mockMvc.perform(post("/api/tenant/admin/users/" + profileId + "/invitation/resend").header("Authorization", admin))
                .andExpect(status().isConflict());
    }

    @Test
    void revokingRemovesThePendingUserAndKillsTheLink() throws Exception {
        var profileId = id(invite(email));
        var token = inbox.token(email);

        mockMvc.perform(delete("/api/tenant/admin/users/" + profileId + "/invitation").header("Authorization", admin))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/tenant/admin/users/" + profileId).header("Authorization", admin))
                .andExpect(status().isNotFound());
        accept(token, PASSWORD, true).andExpect(status().isGone());
        assertThat(users.findByEmail(email)).isEmpty();
        // the address is free to be invited again
        invite(email).andExpect(status().isCreated());
    }

    @Test
    void anExpiredLinkCannotBeUsedButAResendFixesIt() throws Exception {
        var profileId = id(invite(email));
        var token = inbox.token(email);
        var userId = users.findByEmail(email).orElseThrow().getId();
        var invitation = invitations.findFirstByUserIdAndStatus(userId, InvitationStatus.PENDING).orElseThrow();
        invitation.setExpiresAt(LocalDateTime.now().minusMinutes(1));
        invitations.save(invitation);

        accept(token, PASSWORD, true).andExpect(status().isGone())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("expired")));

        mockMvc.perform(post("/api/tenant/admin/users/" + profileId + "/invitation/resend").header("Authorization", admin))
                .andExpect(status().isNoContent());
        accept(inbox.token(email), PASSWORD, true).andExpect(status().isNoContent());
    }

    @Test
    void anotherTenantsAdminCannotResendOrRevoke() throws Exception {
        var profileId = id(invite(email));
        var otherAdmin = access.bearer("TENANT_ADMIN", access.newTenant());

        mockMvc.perform(post("/api/tenant/admin/users/" + profileId + "/invitation/resend").header("Authorization", otherAdmin))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/tenant/admin/users/" + profileId + "/invitation").header("Authorization", otherAdmin))
                .andExpect(status().isNotFound());
        assertThat(users.findByEmail(email)).isPresent();
    }

    @Test
    void aPlatformAdminInvitesAnotherTenantAdmin() throws Exception {
        var platformAdmin = access.platformUser("PLATFORM_ADMIN").bearer();
        mockMvc.perform(post("/api/platform/tenants/" + tenant + "/admin").header("Authorization", platformAdmin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "firstName", "Second", "lastName", "Admin"))))
                .andExpect(status().isCreated());

        login(email, PASSWORD).andExpect(status().isUnauthorized());   // no password yet: the answer reveals nothing
        inbox.accept(email, PASSWORD);
        var bearer = "Bearer " + objectMapper.readTree(login(email, PASSWORD).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).get("accessToken").asText();
        mockMvc.perform(get("/api/tenant/admin/users").header("Authorization", bearer)).andExpect(status().isOk());
    }

    @Test
    void theInvitationPagesArePublicButOnlyAcceptRealTokens() throws Exception {
        mockMvc.perform(post("/auth/invitations/preview").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("token", "made-up"))))
                .andExpect(status().isGone());
        mockMvc.perform(post("/auth/invitations/preview").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    // ── helpers ──

    private ResultActions invite(String address) throws Exception {
        return mockMvc.perform(post("/api/tenant/admin/users").header("Authorization", admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("firstName", "Ravi", "lastName", "Agent", "email", address, "role", "AGENT"))));
    }

    private String id(ResultActions created) throws Exception {
        return objectMapper.readTree(created.andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asText();
    }

    private ResultActions accept(String token, String password, boolean terms) throws Exception {
        return mockMvc.perform(post("/auth/invitations/accept").contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("token", token, "password", password, "acceptTerms", terms))));
    }

    private ResultActions login(String address, String password) throws Exception {
        return mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("username", address, "password", password))));
    }

    private String json(Map<String, ?> body) throws Exception {
        return objectMapper.writeValueAsString(body);
    }
}
