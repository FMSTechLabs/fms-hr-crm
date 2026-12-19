package com.fms.hr_crm.notification;

import com.fms.hr_crm.common.event.EmailAttachment;
import com.fms.hr_crm.common.event.EmailRequestedEvent;
import com.fms.hr_crm.notification.outbox.OutboxDispatcher;
import com.fms.hr_crm.notification.outbox.OutboxEmailRepository;
import com.fms.hr_crm.notification.outbox.OutboxStatus;
import com.fms.hr_crm.support.TestAccess;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** An email is kept only when its change commits, is then sent by the worker, and support staff can see it. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Import(TestAccess.class)
class EmailOutboxIntegrationTest {

    @Autowired ApplicationEventPublisher publisher;
    @Autowired TransactionTemplate transactions;
    @Autowired OutboxEmailRepository repository;
    @Autowired OutboxDispatcher dispatcher;
    @Autowired MockMvc mockMvc;
    @Autowired TestAccess access;

    @Test
    void emailsFollowTheirTransactionAndAreSentOnce() throws Exception {
        var kept = "kept-" + UUID.randomUUID() + "@outbox.local";
        var dropped = "dropped-" + UUID.randomUUID() + "@outbox.local";

        transactions.executeWithoutResult(s -> publisher.publishEvent(new EmailRequestedEvent(kept, "Invoice", "t",
                "<p>h</p>", List.of(new EmailAttachment("i.pdf", "application/pdf", new byte[]{1, 2})))));
        transactions.executeWithoutResult(s -> {
            publisher.publishEvent(new EmailRequestedEvent(dropped, "Never", "t", "h"));
            s.setRollbackOnly();
        });

        assertThat(repository.findAll()).noneMatch(e -> e.getRecipient().equals(dropped));
        dispatcher.dispatch();
        transactions.executeWithoutResult(s -> {
            var email = repository.findAll().stream().filter(e -> e.getRecipient().equals(kept)).findFirst().orElseThrow();
            assertThat(email.getStatus()).isEqualTo(OutboxStatus.SENT);
            assertThat(email.getAttempts()).isEqualTo(1);
            assertThat(email.getHtmlBody()).isNull();
            assertThat(email.getAttachments()).isEmpty();
        });

        var support = access.platformUser("PLATFORM_SUPPORT").bearer();
        mockMvc.perform(get("/api/platform/notifications/emails").param("status", "SENT").header("Authorization", support))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].status").value("SENT"))
                .andExpect(jsonPath("$.content[0].htmlBody").doesNotExist());
        mockMvc.perform(get("/api/platform/notifications/emails/counts").header("Authorization", support))
                .andExpect(jsonPath("$.SENT").isNumber());
        mockMvc.perform(get("/api/platform/notifications/emails")
                .header("Authorization", access.platformUser("PLATFORM_FINANCE").bearer()))
                .andExpect(status().isForbidden());
    }
}
