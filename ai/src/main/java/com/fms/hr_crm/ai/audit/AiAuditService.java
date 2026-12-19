package com.fms.hr_crm.ai.audit;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.UUID;

/** Records every Claude call: feature, agency, model, tokens, how it ended and how long it took. Never the prompt or answer. */
@Service
@Slf4j
public class AiAuditService {

    public void log(AiCall call) {
        if (call.error() == null) {
            log.info("AI call {} for tenant {}: model {}, {} in / {} out tokens, stop {}, {} ms",
                    call.feature(), call.tenantId(), call.model(), call.inputTokens(), call.outputTokens(), call.stopReason(), call.millis());
        } else {
            log.warn("AI call {} for tenant {} failed after {} ms (model {}): {}",
                    call.feature(), call.tenantId(), call.millis(), call.model(), call.error());
        }
    }

    public record AiCall(String feature, UUID tenantId, String model, long inputTokens, long outputTokens, String stopReason,
                         long millis, String error) {
    }
}
