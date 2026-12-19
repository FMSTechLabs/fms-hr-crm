package com.fms.hr_crm.ai.audit;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AiAuditServiceTest {

    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private final AiAuditService audit = new AiAuditService(meters);

    @Test
    void countsRequestsAndTokensPerFeature() {
        audit.log(new AiAuditService.AiCall("lead-scoring", UUID.randomUUID(), "m", 300, 80, "end_turn", 900, null));
        audit.log(new AiAuditService.AiCall("lead-scoring", UUID.randomUUID(), "m", 0, 0, null, 50, "timeout"));

        assertThat(meters.counter("hrcrm.ai.requests", "feature", "lead-scoring", "result", "ok").count()).isEqualTo(1.0);
        assertThat(meters.counter("hrcrm.ai.requests", "feature", "lead-scoring", "result", "error").count()).isEqualTo(1.0);
        assertThat(meters.counter("hrcrm.ai.tokens", "feature", "lead-scoring", "kind", "input").count()).isEqualTo(300.0);
        assertThat(meters.counter("hrcrm.ai.tokens", "feature", "lead-scoring", "kind", "output").count()).isEqualTo(80.0);
    }
}
