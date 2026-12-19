package com.fms.hr_crm.common.observability;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import static org.assertj.core.api.Assertions.assertThat;

class RequestIdTest {

    @Test
    void keepsAPlainIdFromTheProxy() {
        assertThat(RequestId.acceptOrCreate("rnd-1234abcd")).isEqualTo("rnd-1234abcd");
    }

    @Test
    void replacesMissingOddOrLongIds() {
        assertThat(RequestId.acceptOrCreate(null)).hasSize(36);
        assertThat(RequestId.acceptOrCreate("bad id\nINJECTED log line")).hasSize(36).doesNotContain("INJECTED");
        assertThat(RequestId.acceptOrCreate("x".repeat(65))).hasSize(36);
        assertThat(RequestId.acceptOrCreate("short")).hasSize(36);
    }

    @Test
    void currentReadsTheLoggingContext() {
        MDC.put(RequestId.MDC_KEY, "req-00000001");
        try {
            assertThat(RequestId.current()).isEqualTo("req-00000001");
        } finally {
            MDC.remove(RequestId.MDC_KEY);
        }
        assertThat(RequestId.current()).isNull();
    }
}
