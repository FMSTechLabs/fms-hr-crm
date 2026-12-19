package com.fms.hr_crm.auth.notification;

import com.fms.hr_crm.common.event.EmailRequestedEvent;

import com.fms.hr_crm.auth.password.AccountEmailEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.util.HtmlUtils;

import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Builds the password-reset, password-changed and email-verification emails. Link tokens go after {@code #}. */
@Component
@RequiredArgsConstructor
public class AccountEmailComposer {

    private static final DateTimeFormatter EXPIRY = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH);

    private final AppMailProperties properties;

    public EmailRequestedEvent compose(AccountEmailEvent event) {
        var name = StringUtils.hasText(event.firstName()) ? event.firstName().trim() : "there";
        var product = properties.fromName();
        return switch (event.kind()) {
            case PASSWORD_RESET -> withLink(event, name, "Reset your " + product + " password",
                    "We received a request to reset your password. Choose a new one here:",
                    "/reset-password#token=", "Reset password",
                    "If you did not ask for this, ignore this email: your password stays the same.");
            case EMAIL_VERIFICATION -> withLink(event, name, "Confirm your email address",
                    "Please confirm that this is your email address:",
                    "/verify-email#token=", "Confirm email",
                    "If you did not ask for this, you can ignore this email.");
            case PASSWORD_CHANGED -> plain(event, name, "Your " + product + " password was changed",
                    "The password of your account was just changed and you were signed out on every device.",
                    "If this was not you, reset your password straight away and tell your administrator.");
        };
    }

    private EmailRequestedEvent withLink(AccountEmailEvent event, String name, String subject, String intro, String path,
                                  String button, String footer) {
        var link = baseUrl() + path + event.token();
        var expires = EXPIRY.format(event.expiresAt()) + " (server time)";
        var text = """
                Hi %s,

                %s
                %s

                This link can be used once and expires on %s.

                %s
                """.formatted(name, intro, link, expires, footer);
        var html = """
                <div style="font-family:Arial,Helvetica,sans-serif;font-size:15px;line-height:1.5;color:#1f2937;max-width:520px">
                  <p>Hi %s,</p>
                  <p>%s</p>
                  <p><a href="%s" style="display:inline-block;background:#2563eb;color:#ffffff;padding:10px 18px;border-radius:6px;text-decoration:none">%s</a></p>
                  <p>This link can be used once and expires on %s.</p>
                  <p style="color:#6b7280;font-size:13px">%s</p>
                </div>
                """.formatted(esc(name), esc(intro), esc(link), esc(button), esc(expires), esc(footer));
        return new EmailRequestedEvent(event.email(), subject, text, html);
    }

    private EmailRequestedEvent plain(AccountEmailEvent event, String name, String subject, String body, String footer) {
        var text = """
                Hi %s,

                %s

                %s
                """.formatted(name, body, footer);
        var html = """
                <div style="font-family:Arial,Helvetica,sans-serif;font-size:15px;line-height:1.5;color:#1f2937;max-width:520px">
                  <p>Hi %s,</p>
                  <p>%s</p>
                  <p style="color:#6b7280;font-size:13px">%s</p>
                </div>
                """.formatted(esc(name), esc(body), esc(footer));
        return new EmailRequestedEvent(event.email(), subject, text, html);
    }

    private String baseUrl() {
        var url = properties.loginUrl();
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private static String esc(String value) {
        return HtmlUtils.htmlEscape(value == null ? "" : value);
    }
}
