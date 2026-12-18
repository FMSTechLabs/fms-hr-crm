package com.fms.hr_crm.common.ratelimit;

import java.time.Duration;

/** {@code requests} per {@code period}, refilled gradually. */
public record RateLimit(int requests, Duration period) {}
