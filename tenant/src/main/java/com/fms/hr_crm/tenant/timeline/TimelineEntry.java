package com.fms.hr_crm.tenant.timeline;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * One thing that happened to a record. {@code kind} is CREATED, NOTE, TASK, APPOINTMENT, DEAL, CALL or CLIENT;
 * {@code refId} is the id of the note, task and so on.
 */
public record TimelineEntry(String kind, LocalDateTime at, String title, String detail, UUID refId) {
}
