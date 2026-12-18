package com.fms.hr_crm.auth.dto;

import java.time.LocalDateTime;

/** What the accept-invitation page shows. {@code workspaceName} is NULL for platform staff. */
public record InvitationPreviewResponse(String email, String firstName, String lastName, String workspaceName,
                                        String role, LocalDateTime expiresAt) {}
