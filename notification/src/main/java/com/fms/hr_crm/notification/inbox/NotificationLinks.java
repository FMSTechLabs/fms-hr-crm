package com.fms.hr_crm.notification.inbox;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Turns an in-app path into a full link to the web app for emails ({@code app.mail.login-url}). */
@Component
public class NotificationLinks {

    private final String baseUrl;

    public NotificationLinks(@Value("${app.mail.login-url:}") String baseUrl) {
        this.baseUrl = baseUrl == null ? "" : baseUrl.replaceAll("/+$", "");
    }

    /** The full link, or null when there is no path or no web app address. */
    public String absolute(String path) {
        if (path == null || !path.startsWith("/") || baseUrl.isBlank()) {
            return null;
        }
        return baseUrl + path;
    }
}
