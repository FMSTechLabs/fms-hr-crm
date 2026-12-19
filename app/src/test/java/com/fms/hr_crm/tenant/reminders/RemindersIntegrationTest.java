package com.fms.hr_crm.tenant.reminders;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fms.hr_crm.support.InvitationInbox;
import com.fms.hr_crm.support.TestAccess;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** An agent with an appointment soon and a task due today gets one reminder for each in their inbox. */
@SpringBootTest(properties = {"app.reminders.task-hour=0", "app.reminders.initial-delay=1h"})
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Import({TestAccess.class, InvitationInbox.class})
class RemindersIntegrationTest {

    private static final String PASSWORD = "Mango1234x";

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired TestAccess access;
    @Autowired InvitationInbox inbox;
    @Autowired ReminderScheduler scheduler;

    @Test
    void dueAppointmentsAndTasksAreRemindedOnce() throws Exception {
        var tenant = access.newTenant();
        var admin = access.bearer("TENANT_ADMIN", tenant);
        var email = "rem-" + UUID.randomUUID().toString().substring(0, 8) + "@reminders.local";
        mockMvc.perform(post("/api/tenant/admin/users").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("firstName", "Ravi", "lastName", "T", "email", email, "role", "AGENT"))))
                .andExpect(status().isCreated());
        inbox.accept(email, PASSWORD);
        var agent = "Bearer " + body(mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("username", email, "password", PASSWORD))))).get("accessToken").asText();

        // no company settings yet: the agency's clock is UTC
        var soon = LocalDateTime.now(ZoneOffset.UTC).plusMinutes(30).truncatedTo(ChronoUnit.MINUTES);
        var client = body(mockMvc.perform(post("/api/tenant/agent/clients").header("Authorization", agent)
                .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("firstName", "Asha"))))).get("id").asText();
        mockMvc.perform(post("/api/tenant/agent/appointments").header("Authorization", agent)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("clientId", client, "scheduledAt", soon.toString()))))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/tenant/agent/appointments").header("Authorization", agent)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("clientId", client, "scheduledAt", soon.plusDays(3).toString()))))
                .andExpect(status().isCreated());
        var task = body(mockMvc.perform(post("/api/tenant/agent/tasks").header("Authorization", agent)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("title", "Send brochure", "dueDate", LocalDate.now(ZoneOffset.UTC).toString())))))
                .get("id").asText();

        scheduler.run();
        scheduler.run(); // nothing new the second time

        mockMvc.perform(get("/api/notifications").header("Authorization", agent))
                .andExpect(jsonPath("$.unread").value(2))
                .andExpect(jsonPath("$.content[?(@.category=='APPOINTMENT_REMINDER')].body").value("With Asha"))
                .andExpect(jsonPath("$.content[?(@.category=='TASK_REMINDER')].title").value("Task due today: Send brochure"));

        // moving the due date earns a new reminder
        mockMvc.perform(put("/api/tenant/agent/tasks/" + task).header("Authorization", agent)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("dueDate", LocalDate.now(ZoneOffset.UTC).minusDays(1).toString()))))
                .andExpect(status().isOk());
        scheduler.run();
        mockMvc.perform(get("/api/notifications/unread-count").header("Authorization", agent))
                .andExpect(jsonPath("$.unread").value(3));
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private JsonNode body(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }
}
