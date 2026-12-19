package com.fms.hr_crm.notification.outbox;

import com.fms.hr_crm.common.event.EmailRequestedEvent;
import com.fms.hr_crm.notification.email.EmailMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** The email outbox: stores emails, hands them to the sender once, and records how each attempt went. */
@Service
@RequiredArgsConstructor
@Slf4j
public class OutboxService {

    static final int MAX_ERROR_LENGTH = 500;

    private final OutboxEmailRepository repository;
    private final OutboxProperties properties;
    private final OutboxClock clock;
    private final io.micrometer.core.instrument.MeterRegistry meters;

    /** Stores an email in the caller's transaction (or a new one when there is none). */
    @Transactional
    public OutboxEmail enqueue(EmailRequestedEvent event) {
        if (event.to() == null || event.to().isBlank()) {
            throw new IllegalArgumentException("An email needs a recipient");
        }
        var email = new OutboxEmail();
        email.setRecipient(event.to().trim());
        email.setSubject(event.subject());
        email.setTextBody(event.textBody());
        email.setHtmlBody(event.htmlBody());
        event.attachments().forEach(a -> email.getAttachments()
                .add(new OutboxAttachment(a.fileName(), a.contentType(), a.content())));
        email.setStatus(OutboxStatus.PENDING);
        email.setCreatedAt(clock.now());
        email.setNextAttemptAt(email.getCreatedAt());
        var saved = repository.save(email);
        log.info("Email to {} queued: {}", saved.getRecipient(), saved.getSubject());
        count("queued");
        return saved;
    }

    /** Ids of emails due now, oldest first. */
    @Transactional(readOnly = true)
    public List<UUID> due() {
        return repository.findDueIds(OutboxStatus.PENDING, clock.now(), PageRequest.of(0, properties.batchSize()));
    }

    /**
     * Takes an email for sending and returns it ready to send, or nothing when another worker took it first (the
     * version check fails) or it is no longer pending.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<EmailMessage> claim(UUID id) {
        var email = repository.findById(id).filter(e -> e.getStatus() == OutboxStatus.PENDING).orElse(null);
        if (email == null) {
            return Optional.empty();
        }
        email.setStatus(OutboxStatus.SENDING);
        email.setClaimedAt(clock.now());
        email.setAttempts(email.getAttempts() + 1);
        repository.saveAndFlush(email);
        var attachments = email.getAttachments().stream()
                .map(a -> new com.fms.hr_crm.common.event.EmailAttachment(a.getFileName(), a.getContentType(), a.getContent()))
                .toList();
        return Optional.of(new EmailMessage(email.getRecipient(), email.getSubject(), email.getTextBody(),
                email.getHtmlBody(), attachments));
    }

    /** Records a delivery; the bodies and files are dropped since they may hold sign-in links. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void sent(UUID id) {
        repository.findById(id).ifPresent(email -> {
            email.setStatus(OutboxStatus.SENT);
            email.setSentAt(clock.now());
            email.setLastError(null);
            email.setTextBody(null);
            email.setHtmlBody(null);
            email.getAttachments().clear();
            log.info("Email {} to {} sent after {} attempt(s)", id, email.getRecipient(), email.getAttempts());
            count("sent");
        });
    }

    /** Records a failed attempt: waits and tries again, or after the last attempt keeps it as a dead letter. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void failed(UUID id, String error) {
        repository.findById(id).ifPresent(email -> {
            email.setLastError(shorten(error));
            var delays = properties.retryDelays();
            if (email.getAttempts() >= properties.maxAttempts()) {
                email.setStatus(OutboxStatus.DEAD);
                log.error("Email {} to {} gave up after {} attempts: {}", id, email.getRecipient(),
                        email.getAttempts(), email.getLastError());
                count("dead");
            } else {
                email.setStatus(OutboxStatus.PENDING);
                email.setNextAttemptAt(clock.now().plus(delays.get(email.getAttempts() - 1)));
                log.warn("Email {} to {} failed (attempt {}), next try at {}: {}", id, email.getRecipient(),
                        email.getAttempts(), email.getNextAttemptAt(), email.getLastError());
                count("retry");
            }
        });
    }

    /** Puts back emails a worker took but never finished (the app stopped mid-send); returns how many. */
    @Transactional
    public int recoverStuck() {
        var stuck = repository.findByStatusAndClaimedAtBefore(OutboxStatus.SENDING, clock.now().minus(properties.stuckAfter()));
        stuck.forEach(email -> {
            email.setStatus(OutboxStatus.PENDING);
            email.setNextAttemptAt(clock.now());
            log.warn("Email {} to {} was left sending; queued again", email.getId(), email.getRecipient());
        });
        return stuck.size();
    }

    /** Sends a dead (or pending) email again now, with a fresh set of attempts. */
    @Transactional
    public OutboxEmail retry(UUID id) {
        var email = repository.findById(id).orElseThrow(() -> new IllegalArgumentException("Email not found"));
        if (email.getStatus() == OutboxStatus.SENT || email.getStatus() == OutboxStatus.SENDING) {
            throw new IllegalStateException("This email is " + email.getStatus().name().toLowerCase());
        }
        email.setStatus(OutboxStatus.PENDING);
        email.setAttempts(0);
        email.setNextAttemptAt(clock.now());
        log.info("Email {} to {} queued again by staff", id, email.getRecipient());
        return email;
    }

    @Transactional(readOnly = true)
    public Page<OutboxEmail> list(OutboxStatus status, int page, int size) {
        var request = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 200));
        return status == null ? repository.findAllByOrderByCreatedAtDesc(request)
                : repository.findByStatusOrderByCreatedAtDesc(status, request);
    }

    @Transactional(readOnly = true)
    public Map<OutboxStatus, Long> counts() {
        var counts = new EnumMap<OutboxStatus, Long>(OutboxStatus.class);
        for (var status : OutboxStatus.values()) {
            counts.put(status, repository.countByStatus(status));
        }
        return counts;
    }

    static String shorten(String error) {
        if (error == null) {
            return "Unknown error";
        }
        return error.length() <= MAX_ERROR_LENGTH ? error : error.substring(0, MAX_ERROR_LENGTH);
    }

    private void count(String result) {
        meters.counter(com.fms.hr_crm.common.observability.MetricNames.EMAILS, "result", result).increment();
    }
}
