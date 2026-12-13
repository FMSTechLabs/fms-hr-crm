package com.fms.hr_crm.auth.notification;

import com.fms.hr_crm.auth.event.UserCreatedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.util.HtmlUtils;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

/** Builds the welcome email a new user receives, with their login details. */
@Component
@RequiredArgsConstructor
public class WelcomeEmailComposer {

    private final AppMailProperties properties;

    public EmailMessage compose(UserCreatedEvent event) {
        var name = StringUtils.hasText(event.firstName()) ? event.firstName().trim() : "there";
        var workspace = StringUtils.hasText(event.tenantName()) ? event.tenantName().trim() : properties.fromName();
        var role = readableRole(event.role().name());
        var loginUrl = properties.loginUrl();
        var subject = "Your " + workspace + " account is ready";
        var passwordNote = event.mustChangePassword()
                ? "You will be asked to choose a new password when you first sign in."
                : "You can change your password at any time after signing in.";

        var text = """
                Hi %s,

                An account has been created for you on %s as %s.

                Sign in at: %s
                Email: %s
                Temporary password: %s

                %s

                If you were not expecting this email, you can ignore it.
                """.formatted(name, workspace, role, loginUrl, event.email(), event.temporaryPassword(), passwordNote);

        var html = """
                <div style="font-family:Arial,Helvetica,sans-serif;font-size:15px;line-height:1.5;color:#1f2937;max-width:520px">
                  <p>Hi %s,</p>
                  <p>An account has been created for you on <strong>%s</strong> as <strong>%s</strong>.</p>
                  <table style="border-collapse:collapse;margin:12px 0">
                    <tr><td style="padding:4px 12px 4px 0;color:#6b7280">Email</td><td style="padding:4px 0">%s</td></tr>
                    <tr><td style="padding:4px 12px 4px 0;color:#6b7280">Temporary password</td><td style="padding:4px 0;font-family:monospace">%s</td></tr>
                  </table>
                  <p><a href="%s" style="display:inline-block;background:#2563eb;color:#ffffff;padding:10px 18px;border-radius:6px;text-decoration:none">Sign in</a></p>
                  <p>%s</p>
                  <p style="color:#6b7280;font-size:13px">If you were not expecting this email, you can ignore it.</p>
                </div>
                """.formatted(esc(name), esc(workspace), esc(role), esc(event.email()),
                esc(event.temporaryPassword()), esc(loginUrl), esc(passwordNote));

        return new EmailMessage(event.email(), subject, text, html);
    }

    /** TENANT_ADMIN → "Tenant Admin". */
    static String readableRole(String role) {
        return Arrays.stream(role.split("_"))
                .map(part -> part.charAt(0) + part.substring(1).toLowerCase(Locale.ROOT))
                .collect(Collectors.joining(" "));
    }

    private static String esc(String value) {
        return HtmlUtils.htmlEscape(value == null ? "" : value);
    }
}
