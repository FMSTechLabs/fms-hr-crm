package com.fms.hr_crm.app.observability;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LoggingErrorReporterTest {

    @Test
    void countsUnexpectedErrorsByModuleAndType() {
        var meters = new SimpleMeterRegistry();
        var reporter = new LoggingErrorReporter(meters);

        reporter.report(new IllegalStateException("x"), "tenant");
        reporter.report(new IllegalStateException("y"), "tenant");

        assertThat(meters.counter("hrcrm.errors.unexpected", "module", "tenant", "type", "IllegalStateException").count())
                .isEqualTo(2.0);
    }

    @Test
    void neverThrows() {
        var meters = new SimpleMeterRegistry();
        meters.close();
        new LoggingErrorReporter(meters).report(new RuntimeException(), "auth");
    }
}
