package com.fms.hr_crm.auth.login;

import com.fms.hr_crm.auth.entity.RefreshToken;
import com.fms.hr_crm.auth.entity.SessionRevokeReason;
import com.fms.hr_crm.auth.repository.RefreshTokenRepository;
import com.fms.hr_crm.auth.service.SessionService;
import com.fms.hr_crm.auth.token.SecureTokens;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.DisabledException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * Refresh tokens (D2): random 256-bit values stored only as their SHA-256 hash, rotated on every refresh.
 * A replaced token that comes back after the grace period means it was copied: the whole session is ended.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RefreshTokenService {

    private final RefreshTokenRepository repository;
    private final SecureTokens tokens;
    private final SessionService sessionService;
    private final RefreshTokenProperties properties;

    /** A new token for the session; returns the raw value for the client. */
    public String issue(UUID userId, UUID sessionId) {
        var raw = tokens.newToken();
        var token = new RefreshToken();
        token.setTokenHash(tokens.hash(raw));
        token.setUserId(userId);
        token.setSessionId(sessionId);
        token.setExpiresAt(LocalDateTime.now().plusDays(properties.expirationDays()));
        repository.save(token);
        return raw;
    }

    /**
     * Uses up a token at refresh. The caller must run in a transaction that does not roll back on
     * {@link DisabledException}, so that a detected theft stays recorded.
     *
     * @return the used token (its user and session)
     * @throws IllegalArgumentException when unknown, expired or just replaced
     * @throws DisabledException        when it was replaced long ago: the session is ended
     */
    public RefreshToken consume(String raw) {
        var now = LocalDateTime.now();
        var stored = find(raw).orElseThrow(() -> new IllegalArgumentException("Invalid or expired refresh token"));
        if (stored.isRevoked()) {
            refuseReplayed(stored, now);
        }
        stored.setRevoked(true);
        if (stored.getExpiresAt().isBefore(now)) {
            repository.save(stored);
            throw new IllegalArgumentException("Refresh token has expired");
        }
        stored.setReplacedAt(now);
        repository.save(stored);
        return stored;
    }

    /** Revokes a token at sign-out; returns it if it was live. */
    public Optional<RefreshToken> revoke(String raw) {
        return find(raw).filter(token -> !token.isRevoked()).map(token -> {
            token.setRevoked(true);
            return repository.save(token);
        });
    }

    private void refuseReplayed(RefreshToken stored, LocalDateTime now) {
        var replacedAt = stored.getReplacedAt();
        if (replacedAt != null && replacedAt.plus(properties.reuseGrace()).isBefore(now) && stored.getSessionId() != null) {
            log.warn("Refresh token of user {} was used again after it was replaced: ending session {}",
                    stored.getUserId(), stored.getSessionId());
            sessionService.revoke(stored.getSessionId(), SessionRevokeReason.REFRESH_TOKEN_REUSED);
            throw new DisabledException("Your session has ended. Please sign in again.");
        }
        throw new IllegalArgumentException("Invalid or expired refresh token");
    }

    private Optional<RefreshToken> find(String raw) {
        return StringUtils.hasText(raw) ? repository.findByTokenHash(tokens.hash(raw)) : Optional.empty();
    }
}
