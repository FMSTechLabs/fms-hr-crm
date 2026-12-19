package com.fms.hr_crm.auth.service;

import com.fms.hr_crm.auth.access.SessionAccessCache;
import com.fms.hr_crm.auth.dto.ClientInfo;
import com.fms.hr_crm.auth.entity.SessionRevokeReason;
import com.fms.hr_crm.auth.entity.TenantMembership;
import com.fms.hr_crm.auth.entity.User;
import com.fms.hr_crm.auth.entity.UserSession;
import com.fms.hr_crm.auth.repository.RefreshTokenRepository;
import com.fms.hr_crm.auth.repository.UserSessionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class SessionServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");
    private final UserSessionRepository sessions = mock(UserSessionRepository.class);
    private final RefreshTokenRepository refreshTokens = mock(RefreshTokenRepository.class);
    private final SessionAccessCache accessCache = mock(SessionAccessCache.class);
    private final SessionService service =
            new SessionService(sessions, refreshTokens, accessCache, 7, Clock.fixed(NOW, ZoneOffset.UTC));
    private final LocalDateTime now = LocalDateTime.ofInstant(NOW, ZoneOffset.UTC);

    @BeforeEach
    void setUp() {
        when(sessions.save(any(UserSession.class))).thenAnswer(inv -> {
            UserSession s = inv.getArgument(0);
            if (s.getId() == null) s.setId(UUID.randomUUID());
            return s;
        });
    }

    @Test
    void openRecordsUserMembershipDeviceAndExpiry() {
        var user = new User();
        user.setId(UUID.randomUUID());
        var membership = new TenantMembership();
        membership.setId(UUID.randomUUID());

        var session = service.open(user, Optional.of(membership), new ClientInfo("10.0.0.1", "Firefox"));

        assertThat(session.getUserId()).isEqualTo(user.getId());
        assertThat(session.getMembershipId()).isEqualTo(membership.getId());
        assertThat(session.getExpiresAt()).isEqualTo(now.plusDays(7));
        assertThat(session.getIpAddress()).isEqualTo("10.0.0.1");
        assertThat(session.getUserAgent()).isEqualTo("Firefox");
    }

    @Test
    void longUserAgentsAreCut() {
        assertThat(new ClientInfo(null, "x".repeat(400)).userAgent()).hasSize(255);
    }

    @Test
    void findActiveIgnoresRevokedAndExpiredSessions() {
        var revoked = session(now.plusDays(1));
        revoked.setRevokedAt(now.minusMinutes(1));
        var expired = session(now.minusSeconds(1));
        var live = session(now.plusDays(1));

        assertThat(service.findActive(revoked.getId())).isEmpty();
        assertThat(service.findActive(expired.getId())).isEmpty();
        assertThat(service.findActive(live.getId())).containsSame(live);
    }

    @Test
    void revokeEndsTheSessionAndItsRefreshTokens() {
        var live = session(now.plusDays(1));

        service.revoke(live.getId(), SessionRevokeReason.LOGOUT);

        assertThat(live.getRevokedAt()).isEqualTo(now);
        assertThat(live.getRevokeReason()).isEqualTo(SessionRevokeReason.LOGOUT);
        verify(refreshTokens).revokeAllBySessionId(live.getId());
        verify(accessCache).evictSession(live.getId());
    }

    @Test
    void revokeKeepsTheFirstReason() {
        var ended = session(now.plusDays(1));
        ended.setRevokedAt(now.minusHours(1));
        ended.setRevokeReason(SessionRevokeReason.PASSWORD_CHANGED);

        service.revoke(ended.getId(), SessionRevokeReason.LOGOUT);

        assertThat(ended.getRevokeReason()).isEqualTo(SessionRevokeReason.PASSWORD_CHANGED);
    }

    @Test
    void revokeAllEndsEverySessionAndRefreshToken() {
        var userId = UUID.randomUUID();
        service.revokeAll(userId, SessionRevokeReason.PASSWORD_RESET);
        verify(sessions).revokeAllByUserId(eq(userId), eq(SessionRevokeReason.PASSWORD_RESET), eq(now));
        verify(refreshTokens).revokeAllByUserId(userId);
        verify(accessCache).evictUser(userId);
    }

    private UserSession session(LocalDateTime expiresAt) {
        var session = new UserSession();
        session.setId(UUID.randomUUID());
        session.setExpiresAt(expiresAt);
        when(sessions.findById(session.getId())).thenReturn(Optional.of(session));
        return session;
    }

    @Test
    void listActiveShowsLiveSessionsMostRecentFirst() {
        var userId = UUID.randomUUID();
        var older = session(now.plusDays(1));
        older.setLastUsedAt(now.minusHours(2));
        var newer = session(now.plusDays(1));
        newer.setLastUsedAt(now.minusMinutes(1));
        var expired = session(now.minusSeconds(1));
        when(sessions.findAllByUserIdAndRevokedAtIsNull(userId)).thenReturn(List.of(older, expired, newer));

        assertThat(service.listActive(userId)).containsExactly(newer, older);
    }

    @Test
    void usersCanEndOnlyTheirOwnSessions() {
        var userId = UUID.randomUUID();
        var mine = session(now.plusDays(1));
        mine.setUserId(userId);
        var theirs = session(now.plusDays(1));
        theirs.setUserId(UUID.randomUUID());

        service.revokeOwn(userId, mine.getId());
        assertThat(mine.getRevokeReason()).isEqualTo(SessionRevokeReason.REVOKED_BY_USER);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.revokeOwn(userId, theirs.getId()))
                .isInstanceOf(java.util.NoSuchElementException.class);
        assertThat(theirs.getRevokedAt()).isNull();
    }

    @Test
    void revokeOthersKeepsTheCurrentSession() {
        var userId = UUID.randomUUID();
        var current = session(now.plusDays(1));
        current.setUserId(userId);
        var other = session(now.plusDays(1));
        other.setUserId(userId);
        when(sessions.findAllByUserIdAndRevokedAtIsNull(userId)).thenReturn(List.of(current, other));

        assertThat(service.revokeOthers(userId, current.getId())).isEqualTo(1);
        assertThat(current.getRevokedAt()).isNull();
        assertThat(other.getRevokedAt()).isEqualTo(now);
    }
}
