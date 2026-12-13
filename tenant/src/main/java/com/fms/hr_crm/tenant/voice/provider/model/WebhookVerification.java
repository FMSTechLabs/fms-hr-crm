package com.fms.hr_crm.tenant.voice.provider.model;

public record WebhookVerification(boolean valid, String reason) {

    public static WebhookVerification ok() {
        return new WebhookVerification(true, null);
    }

    public static WebhookVerification rejected(String reason) {
        return new WebhookVerification(false, reason);
    }
}
