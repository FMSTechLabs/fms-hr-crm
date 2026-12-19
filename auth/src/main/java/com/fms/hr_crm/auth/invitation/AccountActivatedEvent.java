package com.fms.hr_crm.auth.invitation;

/** A user accepted their invitation; after commit they get a confirmation email. */
public record AccountActivatedEvent(String email, String firstName, String workspaceName) {}
