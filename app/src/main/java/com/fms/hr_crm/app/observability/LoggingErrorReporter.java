package com.fms.hr_crm.app.observability;

import com.fms.hr_crm.common.observability.ErrorReporter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

/**
 * Default {@link ErrorReporter}: counts unexpected errors by module (metric {@code hrcrm.errors.unexpected}) so an
 * alert can fire on them. The stack trace is already logged by the module's exception handler. To send errors to
 * Sentry or similar, register another ErrorReporter bean; this one then steps aside.
 */
@Slf4j
@Component
@ConditionalOnMissingBean(value = ErrorReporter.class, ignored = LoggingErrorReporter.class)
@RequiredArgsConstructor
public class LoggingErrorReporter implements ErrorReporter {

    private final MeterRegistry meters;

    @Override
    public void report(Throwable error, String where) {
        try {
            meters.counter("hrcrm.errors.unexpected", "module", where, "type", error.getClass().getSimpleName()).increment();
            log.debug("Reported unexpected {} in {}", error.getClass().getSimpleName(), where);
        } catch (RuntimeException e) {
            log.warn("Could not report an error: {}", e.getMessage());
        }
    }
}
