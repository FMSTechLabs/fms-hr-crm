package com.fms.hr_crm.auth.login;

import com.fms.hr_crm.auth.entity.RefreshToken;
import com.fms.hr_crm.auth.entity.SessionRevokeReason;
import com.fms.hr_crm.auth.repository.RefreshTokenRepository;
import com.fms.hr_crm.auth.service.SessionService;
import com.fms.hr_crm.auth.token.SecureTokens;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.DisabledException;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class RefreshTokenServiceTest {

    private final RefreshTokenRepository repository = mock(RefreshTokenRepository.class);
    private final SecureTokens tokens = new SecureTokens();
    private final SessionService sessions = mock(SessionService.class);
    private final RefreshTokenService service = new RefreshTokenService(repository, tokens, sessions,
            new RefreshTokenProperties(7, Duration.ofSeconds(30)));
    private final UUID sessionId = UUID.randomUUID();

    private RefreshToken stored(String raw) {
        var token = new RefreshToken();
        token.setTokenHash(tokens.hash(raw));
        token.setUserId(UUID.randomUUID());
        token.setSessionId(sessionId);
        token.setExpiresAt(LocalDateTime.now().plusDays(1));
        when(repository.findByTokenHash(tokens.hash(raw))).thenReturn(Optional.of(token));
        return token;
    }

    @Test
    void issueStoresOnlyTheHash() {
        var raw = service.issue(UUID.randomUUID(), sessionId);
        var saved = ArgumentCaptor.forClass(RefreshToken.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getTokenHash()).isEqualTo(tokens.hash(raw)).doesNotContain(raw);
        assertThat(saved.getValue().getExpiresAt()).isAfter(LocalDateTime.now().plusDays(6));
    }

    @Test
    void consumeUsesTheTokenUpOnce() {
        var token = stored("rt");
        assertThat(service.consume("rt")).isSameAs(token);
        assertThat(token.isRevoked()).isTrue();
        assertThat(token.getReplacedAt()).isNotNull();
    }

    @Test
    void aTokenReplayedJustAfterRotationIsRefusedWithoutEndingTheSession() {
        var token = stored("rt");
        token.setRevoked(true);
        token.setReplacedAt(LocalDateTime.now().minusSeconds(5));
        assertThatThrownBy(() -> service.consume("rt")).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(sessions);
    }

    @Test
    void aTokenReplayedLaterEndsTheSession() {
        var token = stored("rt");
        token.setRevoked(true);
        token.setReplacedAt(LocalDateTime.now().minusMinutes(5));
        assertThatThrownBy(() -> service.consume("rt")).isInstanceOf(DisabledException.class);
        verify(sessions).revoke(sessionId, SessionRevokeReason.REFRESH_TOKEN_REUSED);
    }

    @Test
    void unknownExpiredAndSignedOutTokensAreRefused() {
        assertThatThrownBy(() -> service.consume("nope")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.consume("")).isInstanceOf(IllegalArgumentException.class);
        var expired = stored("old");
        expired.setExpiresAt(LocalDateTime.now().minusMinutes(1));
        assertThatThrownBy(() -> service.consume("old")).hasMessageContaining("expired");
        assertThat(expired.isRevoked()).isTrue();
        var signedOut = stored("out");
        signedOut.setRevoked(true);                   // revoked by logout: never replaced
        assertThatThrownBy(() -> service.consume("out")).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(sessions);
    }

    @Test
    void revokeReturnsOnlyLiveTokens() {
        var token = stored("rt");
        when(repository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));
        assertThat(service.revoke("rt")).containsSame(token);
        assertThat(service.revoke("rt")).isEmpty();
        assertThat(service.revoke(null)).isEmpty();
    }
}
