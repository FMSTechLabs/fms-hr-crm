package com.fms.hr_crm.notification.outbox;

import com.fms.hr_crm.common.event.EmailAttachment;
import com.fms.hr_crm.common.event.EmailRequestedEvent;
import com.fms.hr_crm.notification.api.EmailDeliveryApiAdapter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OutboxServiceTest {

    static final LocalDateTime NOW = LocalDateTime.of(2027, 1, 5, 10, 0);
    private final OutboxEmailRepository repository = mock(OutboxEmailRepository.class);
    private final OutboxProperties properties = new OutboxProperties(true, Duration.ofSeconds(5), 20,
            List.of(Duration.ofMinutes(1), Duration.ofMinutes(5)), Duration.ofMinutes(10));
    private final io.micrometer.core.instrument.simple.SimpleMeterRegistry meters = new io.micrometer.core.instrument.simple.SimpleMeterRegistry();
    private final OutboxService service = new OutboxService(repository, properties,
            new OutboxClock(Clock.fixed(NOW.atZone(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault())), meters);

    @BeforeEach
    void setUp() {
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(repository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private OutboxEmail stored(OutboxStatus status, int attempts) {
        var email = new OutboxEmail();
        email.setId(UUID.randomUUID());
        email.setRecipient("a@x.local");
        email.setSubject("Hi");
        email.setTextBody("t");
        email.setHtmlBody("h");
        email.setStatus(status);
        email.setAttempts(attempts);
        email.setCreatedAt(NOW);
        email.setNextAttemptAt(NOW);
        when(repository.findById(email.getId())).thenReturn(Optional.of(email));
        return email;
    }

    @Test
    void enqueueStoresAPendingEmailWithItsFiles() {
        var email = service.enqueue(new EmailRequestedEvent(" a@x.local ", "Invoice", "t", "h",
                List.of(new EmailAttachment("i.pdf", "application/pdf", new byte[]{1}))));
        assertThat(email.getRecipient()).isEqualTo("a@x.local");
        assertThat(email.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(email.getNextAttemptAt()).isEqualTo(NOW);
        assertThat(email.getAttachments()).singleElement().extracting(OutboxAttachment::getFileName).isEqualTo("i.pdf");
        assertThatThrownBy(() -> service.enqueue(new EmailRequestedEvent(" ", "s", "t", "h")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void claimTakesOnlyPendingEmailsAndCountsTheAttempt() {
        var email = stored(OutboxStatus.PENDING, 0);
        email.getAttachments().add(new OutboxAttachment("f.pdf", "application/pdf", new byte[]{2}));
        var message = service.claim(email.getId()).orElseThrow();
        assertThat(message.to()).isEqualTo("a@x.local");
        assertThat(message.attachments()).hasSize(1);
        assertThat(email.getStatus()).isEqualTo(OutboxStatus.SENDING);
        assertThat(email.getAttempts()).isEqualTo(1);
        assertThat(service.claim(email.getId())).isEmpty();
    }

    @Test
    void sentDropsTheBodies() {
        var email = stored(OutboxStatus.SENDING, 1);
        email.getAttachments().add(new OutboxAttachment("f.pdf", "application/pdf", new byte[]{2}));
        service.sent(email.getId());
        assertThat(email.getStatus()).isEqualTo(OutboxStatus.SENT);
        assertThat(email.getSentAt()).isEqualTo(NOW);
        assertThat(email.getTextBody()).isNull();
        assertThat(email.getHtmlBody()).isNull();
        assertThat(email.getAttachments()).isEmpty();
        org.assertj.core.api.Assertions.assertThat(meters.counter("hrcrm.emails", "result", "sent").count()).isEqualTo(1.0);
    }

    @Test
    void failuresWaitLongerEachTimeThenGiveUp() {
        var email = stored(OutboxStatus.SENDING, 1);
        service.failed(email.getId(), "smtp down");
        assertThat(email.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(email.getNextAttemptAt()).isEqualTo(NOW.plusMinutes(1));
        email.setAttempts(2);
        service.failed(email.getId(), "smtp down");
        assertThat(email.getNextAttemptAt()).isEqualTo(NOW.plusMinutes(5));
        email.setAttempts(3);
        service.failed(email.getId(), "x".repeat(900));
        assertThat(email.getStatus()).isEqualTo(OutboxStatus.DEAD);
        assertThat(email.getLastError()).hasSize(OutboxService.MAX_ERROR_LENGTH);
        assertThat(OutboxService.shorten(null)).isEqualTo("Unknown error");
        org.assertj.core.api.Assertions.assertThat(meters.counter("hrcrm.emails", "result", "dead").count()).isEqualTo(1.0);
        org.assertj.core.api.Assertions.assertThat(meters.counter("hrcrm.emails", "result", "retry").count()).isGreaterThanOrEqualTo(1.0);
    }

    @Test
    void stuckEmailsAreQueuedAgainAndDeadOnesCanBeRetried() {
        var stuck = stored(OutboxStatus.SENDING, 1);
        when(repository.findByStatusAndClaimedAtBefore(OutboxStatus.SENDING, NOW.minusMinutes(10))).thenReturn(List.of(stuck));
        assertThat(service.recoverStuck()).isEqualTo(1);
        assertThat(stuck.getStatus()).isEqualTo(OutboxStatus.PENDING);

        var dead = stored(OutboxStatus.DEAD, 3);
        service.retry(dead.getId());
        assertThat(dead.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(dead.getAttempts()).isZero();
        var sent = stored(OutboxStatus.SENT, 1);
        assertThatThrownBy(() -> service.retry(sent.getId())).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.retry(UUID.randomUUID())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void listsCountsAndTheDeliveryApi() {
        var email = stored(OutboxStatus.DEAD, 3);
        Page<OutboxEmail> page = new PageImpl<>(List.of(email));
        when(repository.findAllByOrderByCreatedAtDesc(any())).thenReturn(page);
        when(repository.findByStatusOrderByCreatedAtDesc(any(), any())).thenReturn(page);
        when(repository.countByStatus(OutboxStatus.DEAD)).thenReturn(1L);
        when(repository.findDueIds(any(), any(), any())).thenReturn(List.of(email.getId()));
        assertThat(service.due()).containsExactly(email.getId());
        var api = new EmailDeliveryApiAdapter(service);
        assertThat(api.list(null, 0, 10).content()).singleElement().satisfies(v -> {
            assertThat(v.status()).isEqualTo("DEAD");
            assertThat(v.nextAttemptAt()).isNull();
        });
        assertThat(api.list("dead", 0, 10).totalElements()).isEqualTo(1);
        assertThatThrownBy(() -> api.list("nope", 0, 10)).isInstanceOf(IllegalArgumentException.class);
        assertThat(api.counts()).containsEntry("DEAD", 1L).containsEntry("SENT", 0L);
        assertThat(api.retry(email.getId()).status()).isEqualTo("PENDING");
    }
}
