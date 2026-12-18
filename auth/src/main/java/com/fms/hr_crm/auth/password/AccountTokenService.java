package com.fms.hr_crm.auth.password;

import com.fms.hr_crm.auth.entity.AccountToken;
import com.fms.hr_crm.auth.entity.AccountTokenPurpose;
import com.fms.hr_crm.auth.token.LinkUnavailableException;
import com.fms.hr_crm.auth.repository.AccountTokenRepository;
import com.fms.hr_crm.auth.token.SecureTokens;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.UUID;

/** Issues and redeems single-use emailed links. Only the token hash is stored. */
@Service
@RequiredArgsConstructor
public class AccountTokenService {

    private final AccountTokenRepository repository;
    private final SecureTokens tokens;
    private final AccountSecurityProperties properties;

    /** Whether this user may be sent another link of this purpose now (at most {@code linksPerHour}). */
    public boolean mayIssue(UUID userId, AccountTokenPurpose purpose) {
        return repository.countByUserIdAndPurposeAndCreatedAtAfter(userId, purpose, LocalDateTime.now().minusHours(1))
                < properties.linksPerHour();
    }

    /** A new link; returns the raw token for the email. */
    public Issued issue(UUID userId, AccountTokenPurpose purpose, Duration lifetime) {
        var raw = tokens.newToken();
        var token = new AccountToken();
        token.setUserId(userId);
        token.setPurpose(purpose);
        token.setTokenHash(tokens.hash(raw));
        token.setExpiresAt(LocalDateTime.now().plus(lifetime));
        repository.save(token);
        return new Issued(raw, token.getExpiresAt());
    }

    /**
     * Uses up the link and every other open link of the same purpose for that user.
     *
     * @return the user the link was for
     * @throws LinkUnavailableException (410) when unknown, used or expired
     */
    public UUID redeem(String raw, AccountTokenPurpose purpose) {
        if (!StringUtils.hasText(raw)) {
            throw new LinkUnavailableException("This link is not valid");
        }
        var now = LocalDateTime.now();
        var token = repository.findByTokenHashAndPurpose(tokens.hash(raw), purpose)
                .filter(t -> t.isUsable(now))
                .orElseThrow(() -> new LinkUnavailableException(
                        "This link is not valid, has expired or has already been used. Please ask for a new one."));
        repository.useAll(token.getUserId(), purpose, now);
        return token.getUserId();
    }

    public record Issued(String token, LocalDateTime expiresAt) {}
}
