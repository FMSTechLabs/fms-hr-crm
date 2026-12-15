package com.fms.hr_crm.auth.service;

import com.fms.hr_crm.auth.access.SessionAccessCache;
import com.fms.hr_crm.auth.dto.ClientInfo;
import com.fms.hr_crm.auth.entity.SessionRevokeReason;
import com.fms.hr_crm.auth.entity.TenantMembership;
import com.fms.hr_crm.auth.entity.User;
import com.fms.hr_crm.auth.entity.UserSession;
import com.fms.hr_crm.auth.repository.RefreshTokenRepository;
import com.fms.hr_crm.auth.repository.UserSessionRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * Login sessions. A session lives as long as its refresh tokens (rotated inside it) and ends on logout, a password
 * change or reset, or when the account or membership is disabled. Ending a session also revokes its refresh tokens.
 */
@Service
@Slf4j
public class SessionService {

    private final UserSessionRepository sessionRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final SessionAccessCache accessCache;
    private final long sessionDays;
    private final Clock clock;

    @Autowired   // two constructors: this one is Spring's; the other is for tests with a fixed clock
    public SessionService(UserSessionRepository sessionRepository,
                          RefreshTokenRepository refreshTokenRepository,
                          SessionAccessCache accessCache,
                          @Value("${auth.refresh-token.expiration-days:7}") long sessionDays,
                          ObjectProvider<Clock> clock) {
        this(sessionRepository, refreshTokenRepository, accessCache, sessionDays,
                clock.getIfAvailable(Clock::systemDefaultZone));
    }

    SessionService(UserSessionRepository sessionRepository, RefreshTokenRepository refreshTokenRepository,
                   SessionAccessCache accessCache, long sessionDays, Clock clock) {
        this.sessionRepository = sessionRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.accessCache = accessCache;
        this.sessionDays = sessionDays;
        this.clock = clock;
    }

    /** Starts a session for a successful login. {@code membership} is empty for platform users. */
    @Transactional
    public UserSession open(User user, Optional<TenantMembership> membership, ClientInfo client) {
        var now = LocalDateTime.now(clock);
        var session = new UserSession();
        session.setUserId(user.getId());
        session.setMembershipId(membership.map(TenantMembership::getId).orElse(null));
        session.setCreatedAt(now);
        session.setLastUsedAt(now);
        session.setExpiresAt(now.plusDays(sessionDays));
        session.setIpAddress(client.ipAddress());
        session.setUserAgent(client.userAgent());
        var saved = sessionRepository.save(session);
        log.debug("Session {} opened for {}", saved.getId(), user.getEmail());
        return saved;
    }

    /** The session if it exists and is neither revoked nor expired. */
    public Optional<UserSession> findActive(UUID sessionId) {
        var now = LocalDateTime.now(clock);
        return sessionRepository.findById(sessionId).filter(s -> s.isActiveAt(now));
    }

    /** Records that the session was used (on refresh), so users can see when a device was last active. */
    @Transactional
    public void touch(UserSession session) {
        session.setLastUsedAt(LocalDateTime.now(clock));
        sessionRepository.save(session);
    }

    /** Ends one session and its refresh tokens. Ending an ended session does nothing. */
    @Transactional
    public void revoke(UUID sessionId, SessionRevokeReason reason) {
        sessionRepository.findById(sessionId).filter(s -> s.getRevokedAt() == null).ifPresent(session -> {
            session.setRevokedAt(LocalDateTime.now(clock));
            session.setRevokeReason(reason);
            sessionRepository.save(session);
            log.info("Session {} of user {} ended ({})", sessionId, session.getUserId(), reason);
        });
        refreshTokenRepository.revokeAllBySessionId(sessionId);
        accessCache.evictSession(sessionId);
    }

    /** Ends every session of a user and all their refresh tokens (sign out everywhere). */
    @Transactional
    public void revokeAll(UUID userId, SessionRevokeReason reason) {
        int ended = sessionRepository.revokeAllByUserId(userId, reason, LocalDateTime.now(clock));
        refreshTokenRepository.revokeAllByUserId(userId);
        accessCache.evictUser(userId);
        log.info("Ended {} session(s) of user {} ({})", ended, userId, reason);
    }
}
