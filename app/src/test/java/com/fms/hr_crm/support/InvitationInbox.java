package com.fms.hr_crm.support;

import com.fms.hr_crm.auth.invitation.InvitationSentEvent;
import com.fms.hr_crm.auth.invitation.InvitationService;
import com.fms.hr_crm.auth.password.AccountEmailEvent;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.event.EventListener;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Stands in for users' mailboxes: keeps the latest invitation, reset and verification tokens sent to each address, and accepts it the way
 * the accept-invitation page does. Add with {@code @Import(InvitationInbox.class)}.
 */
@TestComponent
public class InvitationInbox {

    private final Map<String, String> latestToken = new ConcurrentHashMap<>();
    private final Map<String, InvitationSentEvent> latestInvitation = new ConcurrentHashMap<>();
    private final Map<String, String> latestAccountToken = new ConcurrentHashMap<>();
    private final InvitationService invitationService;

    public InvitationInbox(InvitationService invitationService) {
        this.invitationService = invitationService;
    }

    @EventListener
    void onInvitationSent(InvitationSentEvent event) {
        latestToken.put(event.email().trim().toLowerCase(), event.token());
        latestInvitation.put(event.email().trim().toLowerCase(), event);
    }

    /** The latest invitation email sent to this address. */
    public InvitationSentEvent invitation(String email) {
        return Optional.ofNullable(latestInvitation.get(email.trim().toLowerCase()))
                .orElseThrow(() -> new AssertionError("No invitation was sent to " + email));
    }

    @EventListener
    void onAccountEmail(AccountEmailEvent event) {
        if (event.token() != null) {
            latestAccountToken.put(event.kind() + ":" + event.email().trim().toLowerCase(), event.token());
        }
    }

    /** The token of the latest password-reset or verification link sent to this address. */
    public String linkToken(String email, AccountEmailEvent.Kind kind) {
        return Optional.ofNullable(latestAccountToken.get(kind + ":" + email.trim().toLowerCase()))
                .orElseThrow(() -> new AssertionError("No " + kind + " link was sent to " + email));
    }

    /** Whether any link of this kind was sent to this address. */
    public boolean hasLink(String email, AccountEmailEvent.Kind kind) {
        return latestAccountToken.containsKey(kind + ":" + email.trim().toLowerCase());
    }

    /** The token of the latest invitation sent to this address. */
    public String token(String email) {
        return Optional.ofNullable(latestToken.get(email.trim().toLowerCase()))
                .orElseThrow(() -> new AssertionError("No invitation was sent to " + email));
    }

    /** Accepts the latest invitation sent to this address with this password. */
    public void accept(String email, String password) {
        invitationService.accept(token(email), password, true);
    }
}
