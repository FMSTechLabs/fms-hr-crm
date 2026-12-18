package com.fms.hr_crm.auth.password;

import com.fms.hr_crm.auth.entity.AccountToken;
import com.fms.hr_crm.auth.entity.AccountTokenPurpose;
import com.fms.hr_crm.auth.repository.AccountTokenRepository;
import com.fms.hr_crm.auth.token.LinkUnavailableException;
import com.fms.hr_crm.auth.token.SecureTokens;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class AccountTokenServiceTest {

    private final AccountTokenRepository repository = mock(AccountTokenRepository.class);
    private final SecureTokens tokens = new SecureTokens();
    private final AccountTokenService service = new AccountTokenService(repository, tokens,
            new AccountSecurityProperties(8, 5, Duration.ofHours(1), Duration.ofHours(24), 3));
    private final UUID userId = UUID.randomUUID();

    @Test
    void issueStoresOnlyTheHash() {
        var issued = service.issue(userId, AccountTokenPurpose.PASSWORD_RESET, Duration.ofHours(1));
        var saved = ArgumentCaptor.forClass(AccountToken.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getTokenHash()).isEqualTo(tokens.hash(issued.token())).isNotEqualTo(issued.token());
        assertThat(issued.expiresAt()).isAfter(LocalDateTime.now().plusMinutes(59));
    }

    @Test
    void mayIssueStopsAtTheHourlyLimit() {
        when(repository.countByUserIdAndPurposeAndCreatedAtAfter(eq(userId), eq(AccountTokenPurpose.PASSWORD_RESET), any()))
                .thenReturn(2L, 3L);
        assertThat(service.mayIssue(userId, AccountTokenPurpose.PASSWORD_RESET)).isTrue();
        assertThat(service.mayIssue(userId, AccountTokenPurpose.PASSWORD_RESET)).isFalse();
    }

    @Test
    void redeemUsesUpEveryOpenLinkOfThatPurpose() {
        var token = new AccountToken();
        token.setUserId(userId);
        token.setExpiresAt(LocalDateTime.now().plusMinutes(10));
        when(repository.findByTokenHashAndPurpose(tokens.hash("raw"), AccountTokenPurpose.PASSWORD_RESET))
                .thenReturn(Optional.of(token));

        assertThat(service.redeem("raw", AccountTokenPurpose.PASSWORD_RESET)).isEqualTo(userId);
        verify(repository).useAll(eq(userId), eq(AccountTokenPurpose.PASSWORD_RESET), any());
    }

    @Test
    void usedExpiredAndUnknownLinksAreRefused() {
        var used = new AccountToken();
        used.setExpiresAt(LocalDateTime.now().plusMinutes(10));
        used.setUsedAt(LocalDateTime.now());
        when(repository.findByTokenHashAndPurpose(tokens.hash("used"), AccountTokenPurpose.PASSWORD_RESET))
                .thenReturn(Optional.of(used));
        var expired = new AccountToken();
        expired.setExpiresAt(LocalDateTime.now().minusMinutes(1));
        when(repository.findByTokenHashAndPurpose(tokens.hash("old"), AccountTokenPurpose.PASSWORD_RESET))
                .thenReturn(Optional.of(expired));

        for (var raw : new String[] {"used", "old", "unknown", ""}) {
            assertThatThrownBy(() -> service.redeem(raw, AccountTokenPurpose.PASSWORD_RESET))
                    .isInstanceOf(LinkUnavailableException.class);
        }
        verify(repository, never()).useAll(any(), any(), any());
    }
}
