package com.fms.hr_crm.tenant.exception;

import com.fms.hr_crm.common.observability.ErrorReporter;
import com.fms.hr_crm.common.observability.RequestId;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class GlobalExceptionHandlerTest {

    @Test
    void anUnexpectedErrorIsReportedAndTheAnswerQuotesTheRequestId() {
        var reporter = mock(ErrorReporter.class);
        var boom = new NullPointerException("secret detail");
        MDC.put(RequestId.MDC_KEY, "req-12345678");
        try {
            var response = new GlobalExceptionHandler(reporter).handleGeneral(boom);

            assertThat(response.getStatusCode().value()).isEqualTo(500);
            assertThat(response.getBody()).extractingByKey("message").asString()
                    .contains("req-12345678").doesNotContain("secret detail");
            verify(reporter).report(boom, "tenant");
        } finally {
            MDC.remove(RequestId.MDC_KEY);
        }
    }
}
