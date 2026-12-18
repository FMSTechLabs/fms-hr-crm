package com.fms.hr_crm.auth.invitation;

import org.junit.jupiter.api.Test;

import java.util.HashSet;

import static org.assertj.core.api.Assertions.assertThat;

class InvitationTokensTest {

    private final InvitationTokens tokens = new InvitationTokens();

    @Test
    void tokensAreLongUrlSafeAndUnique() {
        var seen = new HashSet<String>();
        for (int i = 0; i < 100; i++) {
            var token = tokens.newToken();
            assertThat(token).hasSize(43).matches("[A-Za-z0-9_-]+");
            assertThat(seen.add(token)).isTrue();
        }
    }

    @Test
    void theHashIsStableSha256Hex() {
        assertThat(tokens.hash("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        assertThat(tokens.hash("abc")).isEqualTo(tokens.hash("abc")).isNotEqualTo(tokens.hash("abd"));
    }
}
