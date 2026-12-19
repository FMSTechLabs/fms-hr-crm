package com.fms.hr_crm.notification.outbox;

/** PENDING: waiting to be sent (first time or a retry); SENDING: a worker has it; SENT; DEAD: gave up, staff may retry. */
public enum OutboxStatus {
    PENDING, SENDING, SENT, DEAD
}
