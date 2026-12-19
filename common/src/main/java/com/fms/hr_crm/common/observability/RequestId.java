package com.fms.hr_crm.common.observability;

import org.slf4j.MDC;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * The id of the web request being handled, kept in the logging context (MDC key {@value #MDC_KEY}) so every log line
 * of one request carries it, and sent back in the {@value #HEADER} header and in error bodies for support.
 */
public final class RequestId {

    public static final String HEADER = "X-Request-Id";
    public static final String MDC_KEY = "requestId";
    private static final Pattern SAFE = Pattern.compile("[A-Za-z0-9._-]{8,64}");

    private RequestId() {
    }

    /** Keeps an id sent by a proxy when it is plain and short enough to log; otherwise makes a new one. */
    public static String acceptOrCreate(String incoming) {
        return incoming != null && SAFE.matcher(incoming).matches() ? incoming : UUID.randomUUID().toString();
    }

    /** The current request's id, or null outside a web request. */
    public static String current() {
        return MDC.get(MDC_KEY);
    }
}
