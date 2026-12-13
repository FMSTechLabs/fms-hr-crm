package com.fms.hr_crm.auth.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fms.hr_crm.auth.notification.EmailMessage;
import com.fms.hr_crm.auth.notification.EmailSender;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** POST /auth/register sends the welcome email after the user is committed. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class UserCreatedEmailIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @MockitoBean EmailSender emailSender;

    @Test
    void registeringAUserSendsAWelcomeEmail() throws Exception {
        var login = mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("username", "owner@hrcrm.local", "password", "Owner123!"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var token = objectMapper.readTree(login).get("accessToken").asText();

        mockMvc.perform(post("/auth/register").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "welcome@x.local", "password", "Password1!", "firstName", "Wel",
                                "lastName", "Come", "role", "PLATFORM_VIEWER", "userType", "PLATFORM"))))
                .andExpect(status().isCreated());

        var captor = ArgumentCaptor.forClass(EmailMessage.class);
        verify(emailSender, timeout(5000)).send(captor.capture());
        assertThat(captor.getValue().to()).isEqualTo("welcome@x.local");
        assertThat(captor.getValue().textBody()).contains("Password1!", "Hi Wel");
    }
}
