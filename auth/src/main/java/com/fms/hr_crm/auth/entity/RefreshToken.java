package com.fms.hr_crm.auth.entity;

import com.fms.hr_crm.auth.AuthSchema;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(schema = AuthSchema.NAME, name = "refresh_tokens")
@Getter
@Setter
@NoArgsConstructor
public class RefreshToken {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.TIME)
    private UUID id;

    /** SHA-256 of the token; the token itself is only ever in the client's hands. */
    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    /** When this token was swapped for a new one at refresh. */
    @Column(name = "replaced_at")
    private LocalDateTime replacedAt;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    /** The login session this token belongs to; NULL only for tokens issued before sessions existed. */
    @Column(name = "session_id")
    private UUID sessionId;

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @Column(nullable = false)
    private boolean revoked = false;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
