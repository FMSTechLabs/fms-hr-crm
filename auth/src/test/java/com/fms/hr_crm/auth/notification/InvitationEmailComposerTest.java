package com.fms.hr_crm.auth.notification;

import com.fms.hr_crm.auth.invitation.AccountActivatedEvent;
import com.fms.hr_crm.auth.invitation.InvitationSentEvent;
import com.fms.hr_crm.common.model.UserRole;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class InvitationEmailComposerTest {

    private final InvitationEmailComposer composer =
            new InvitationEmailComposer(new AppMailProperties(true, "no-reply@x.local", "HR CRM", "https://app.x.local/"));

    @Test
    void invitationLinksToTheAcceptPageWithTheTokenAfterTheHash() {
        var email = composer.invitation(new InvitationSentEvent("ravi@x.local", "Ravi", "Acme <Staffing>",
                UserRole.SALES_AGENT, "tok123", LocalDateTime.of(2026, 12, 20, 9, 30)));

        assertThat(email.to()).isEqualTo("ravi@x.local");
        assertThat(email.subject()).isEqualTo("You're invited to join Acme <Staffing>");
        assertThat(email.textBody()).contains("https://app.x.local/accept-invitation#token=tok123")
                .contains("Sales Agent").contains("20 Dec 2026, 09:30").doesNotContainIgnoringCase("password:");
        assertThat(email.htmlBody()).contains("Acme &lt;Staffing&gt;").doesNotContain("<Staffing>");
    }

    @Test
    void aNewOrganisationsOwnerIsAskedToActivateTheAccount() {
        var email = composer.invitation(new InvitationSentEvent("o@x.local", "Olga", "Acme <Homes>",
                UserRole.TENANT_OWNER, "tok9", LocalDateTime.of(2026, 12, 20, 9, 30), true));
        assertThat(email.subject()).isEqualTo("Activate your Acme <Homes> account");
        assertThat(email.textBody()).contains("Thanks for registering Acme <Homes>")
                .contains("https://app.x.local/accept-invitation#token=tok9");
        assertThat(email.htmlBody()).contains("Activate account").contains("Acme &lt;Homes&gt;");
    }

    @Test
    void platformStaffInvitationsNameTheProduct() {
        var email = composer.invitation(new InvitationSentEvent("s@x.local", null, null,
                UserRole.PLATFORM_ADMIN, "t", LocalDateTime.now()));
        assertThat(email.subject()).isEqualTo("You're invited to join HR CRM");
        assertThat(email.textBody()).startsWith("Hi there,");
    }

    @Test
    void activationEmailLinksToSignIn() {
        var email = composer.activated(new AccountActivatedEvent("ravi@x.local", "Ravi", "Acme"));
        assertThat(email.subject()).isEqualTo("Your Acme account is active");
        assertThat(email.textBody()).contains("https://app.x.local\n");
    }

    @Test
    void readableRoleTitleCasesEachWord() {
        assertThat(InvitationEmailComposer.readableRole("TENANT_ADMIN")).isEqualTo("Tenant Admin");
    }
}
