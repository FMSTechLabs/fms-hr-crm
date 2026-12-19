package com.fms.hr_crm.notification.outbox;

import com.fms.hr_crm.notification.email.EmailSender;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Sends what is due in the outbox every few seconds, off any request thread. The mail server is called outside a
 * database transaction; each result is recorded in its own short one.
 */
@Component
@ConditionalOnProperty(prefix = "app.notification.outbox", name = "enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
@Slf4j
public class OutboxDispatcher {

    private final OutboxService outbox;
    private final EmailSender sender;

    @Scheduled(fixedDelayString = "${app.notification.outbox.poll-delay:5s}", initialDelayString = "${app.notification.outbox.poll-delay:5s}")
    public void tick() {
        dispatch();
    }

    /** One pass: recovers stuck emails, then sends each due one. Returns how many were sent. */
    public int dispatch() {
        outbox.recoverStuck();
        int sent = 0;
        for (var id : outbox.due()) {
            try {
                var message = outbox.claim(id);
                if (message.isEmpty()) {
                    continue;
                }
                try {
                    sender.send(message.get());
                } catch (RuntimeException e) {
                    log.debug("Email {} failure detail", id, e);
                    outbox.failed(id, e.getMessage());
                    continue;
                }
                outbox.sent(id);
                sent++;
            } catch (OptimisticLockingFailureException e) {
                log.debug("Email {} was taken by another worker", id);
            }
        }
        if (sent > 0) {
            log.info("Outbox pass sent {} email(s)", sent);
        }
        return sent;
    }
}
