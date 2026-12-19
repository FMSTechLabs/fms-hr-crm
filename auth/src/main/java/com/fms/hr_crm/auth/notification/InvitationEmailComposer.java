package com.fms.hr_crm.auth.notification;

import com.fms.hr_crm.common.event.EmailRequestedEvent;

import com.fms.hr_crm.auth.invitation.AccountActivatedEvent;
import com.fms.hr_crm.auth.invitation.InvitationSentEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.util.HtmlUtils;

import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Builds the invitation email (a single-use link, never a password) and the confirmation sent once the account is
 * active. The token goes after {@code #} in the link, so browsers never send it to any server in a URL.
 */
@Component
@RequiredArgsConstructor
public class InvitationEmailComposer {

    static final String ACCEPT_PATH = "/accept-invitation#token=";
    private static final DateTimeFormatter EXPIRY = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH);

    private final AppMailProperties properties;

    public EmailRequestedEvent invitation(InvitationSentEvent event) {
        return event.activation() ? activation(event) : joinInvitation(event);
    }

    /** For the owner of a newly registered organisation: confirm the email and choose a password. */
    private EmailRequestedEvent activation(InvitationSentEvent event) {
        var name = greetingName(event.firstName());
        var workspace = workspace(event.workspaceName());
        var link = baseUrl() + ACCEPT_PATH + event.token();
        var expires = EXPIRY.format(event.expiresAt()) + " (server time)";
        var subject = "Activate your " + workspace + " account";

        var text = """
                Hi %s,

                Thanks for registering %s. Open this link to confirm your email address and activate the account:
                %s

                This link can be used once and expires on %s.

                If you did not register, you can ignore this email and nothing will be activated.
                """.formatted(name, workspace, link, expires);

        var html = """
                <div style="font-family:Arial,Helvetica,sans-serif;font-size:15px;line-height:1.5;color:#1f2937;max-width:520px">
                  <p>Hi %s,</p>
                  <p>Thanks for registering <strong>%s</strong>. Open the link to confirm your email address and activate the account.</p>
                  <p><a href="%s" style="display:inline-block;background:#2563eb;color:#ffffff;padding:10px 18px;border-radius:6px;text-decoration:none">Activate account</a></p>
                  <p>This link can be used once and expires on %s.</p>
                  <p style="color:#6b7280;font-size:13px">If you did not register, you can ignore this email and nothing will be activated.</p>
                </div>
                """.formatted(esc(name), esc(workspace), esc(link), esc(expires));
        return new EmailRequestedEvent(event.email(), subject, text, html);
    }

    private EmailRequestedEvent joinInvitation(InvitationSentEvent event) {
        var name = greetingName(event.firstName());
        var workspace = workspace(event.workspaceName());
        var role = readableRole(event.role().name());
        var link = baseUrl() + ACCEPT_PATH + event.token();
        var expires = EXPIRY.format(event.expiresAt()) + " (server time)";
        var subject = "You're invited to join " + workspace;

        var text = """
                Hi %s,

                You have been invited to join %s as %s.

                Accept the invitation and choose your password here:
                %s

                This link can be used once and expires on %s.

                If you were not expecting this invitation, you can ignore this email.
                """.formatted(name, workspace, role, link, expires);

        var html = """
                <div style="font-family:Arial,Helvetica,sans-serif;font-size:15px;line-height:1.5;color:#1f2937;max-width:520px">
                  <p>Hi %s,</p>
                  <p>You have been invited to join <strong>%s</strong> as <strong>%s</strong>.</p>
                  <p><a href="%s" style="display:inline-block;background:#2563eb;color:#ffffff;padding:10px 18px;border-radius:6px;text-decoration:none">Accept invitation</a></p>
                  <p>This link can be used once and expires on %s.</p>
                  <p style="color:#6b7280;font-size:13px">If you were not expecting this invitation, you can ignore this email.</p>
                </div>
                """.formatted(esc(name), esc(workspace), esc(role), esc(link), esc(expires));
        return new EmailRequestedEvent(event.email(), subject, text, html);
    }

    public EmailRequestedEvent activated(AccountActivatedEvent event) {
        var name = greetingName(event.firstName());
        var workspace = workspace(event.workspaceName());
        var loginUrl = baseUrl();
        var subject = "Your " + workspace + " account is active";

        var text = """
                Hi %s,

                Your account on %s is now active. Sign in at:
                %s

                If you did not set up this account, contact your administrator.
                """.formatted(name, workspace, loginUrl);

        var html = """
                <div style="font-family:Arial,Helvetica,sans-serif;font-size:15px;line-height:1.5;color:#1f2937;max-width:520px">
                  <p>Hi %s,</p>
                  <p>Your account on <strong>%s</strong> is now active.</p>
                  <p><a href="%s" style="display:inline-block;background:#2563eb;color:#ffffff;padding:10px 18px;border-radius:6px;text-decoration:none">Sign in</a></p>
                  <p style="color:#6b7280;font-size:13px">If you did not set up this account, contact your administrator.</p>
                </div>
                """.formatted(esc(name), esc(workspace), esc(loginUrl));
        return new EmailRequestedEvent(event.email(), subject, text, html);
    }

    /** TENANT_ADMIN → "Tenant Admin". */
    static String readableRole(String role) {
        return Arrays.stream(role.split("_"))
                .map(part -> part.charAt(0) + part.substring(1).toLowerCase(Locale.ROOT))
                .collect(Collectors.joining(" "));
    }

    private String baseUrl() {
        var url = properties.loginUrl();
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private String workspace(String workspaceName) {
        return StringUtils.hasText(workspaceName) ? workspaceName.trim() : properties.fromName();
    }

    private static String greetingName(String firstName) {
        return StringUtils.hasText(firstName) ? firstName.trim() : "there";
    }

    private static String esc(String value) {
        return HtmlUtils.htmlEscape(value == null ? "" : value);
    }
}
