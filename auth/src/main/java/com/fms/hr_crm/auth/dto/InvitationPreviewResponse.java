package com.fms.hr_crm.auth.dto;

import java.time.LocalDateTime;

/**
 * What the accept-invitation page shows. {@code workspaceName} is NULL for platform staff. {@code existingAccount}:
 * the person already has a password (they belong to another organisation), so the page asks for none.
 */
public record InvitationPreviewResponse(String email, String firstName, String lastName, String workspaceName,
                                        String role, LocalDateTime expiresAt, boolean existingAccount) {}
