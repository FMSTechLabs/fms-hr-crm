package com.fms.hr_crm.tenant.voice.provider.mock;

import java.util.Map;

/** A rendered webhook request (body + headers), as the sandbox would POST it to the CRM. */
public record SignedWebhook(String body, Map<String, String> headers) {}
