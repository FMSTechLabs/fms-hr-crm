package com.fms.hr_crm.tenant.voice.provider.model;

import java.time.Instant;

public record CallInitiationResult(String providerCallId, NormalizedCallStatus status, Instant acceptedAt) {}
