package com.fms.hr_crm.common.observability;

/**
 * Where unexpected errors go besides the log. The app registers one implementation; an error-tracking service
 * (Sentry or similar) can be plugged in by replacing that bean, without touching the modules.
 */
public interface ErrorReporter {

    /** Reports an error nobody handled. Must never throw. */
    void report(Throwable error, String where);
}
