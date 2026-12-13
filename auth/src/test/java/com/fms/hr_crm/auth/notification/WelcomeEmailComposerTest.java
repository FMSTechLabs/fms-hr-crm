package com.fms.hr_crm.auth.notification;

import com.fms.hr_crm.auth.entity.UserType;
import com.fms.hr_crm.auth.event.UserCreatedEvent;
import com.fms.hr_crm.common.model.UserRole;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class WelcomeEmailComposerTest {

    private final WelcomeEmailComposer composer = new WelcomeEmailComposer(
            new AppMailProperties(true, "no-reply@hrcrm.test", "HR CRM", "https://app.hrcrm.test"));

    private UserCreatedEvent event(String firstName, String tenantName, boolean mustChange) {
        return new UserCreatedEvent("asha@acme.test", firstName, "Rao", UserRole.TENANT_ADMIN, UserType.TENANT,
                tenantName, "Temp1234!", mustChange, "owner@hrcrm.test");
    }

    @Test
    void includesLoginLinkEmailPasswordAndWorkspace() {
        var message = composer.compose(event("Asha", "Acme Staffing", true));

        assertThat(message.to()).isEqualTo("asha@acme.test");
        assertThat(message.subject()).isEqualTo("Your Acme Staffing account is ready");
        assertThat(message.textBody()).contains("Hi Asha", "Tenant Admin", "https://app.hrcrm.test",
                "asha@acme.test", "Temp1234!", "choose a new password");
        assertThat(message.htmlBody()).contains("href=\"https://app.hrcrm.test\"", "Temp1234!");
    }

    @Test
    void fallsBackToProductNameAndGenericGreeting() {
        var message = composer.compose(event(null, null, false));

        assertThat(message.subject()).isEqualTo("Your HR CRM account is ready");
        assertThat(message.textBody()).contains("Hi there", "change your password at any time");
    }

    @Test
    void escapesUserSuppliedTextInHtml() {
        var message = composer.compose(event("<script>x</script>", "A&B", true));

        assertThat(message.htmlBody()).doesNotContain("<script>").contains("&lt;script&gt;", "A&amp;B");
    }

    @Test
    void readableRoleTurnsEnumIntoWords() {
        assertThat(WelcomeEmailComposer.readableRole("PLATFORM_ADMIN")).isEqualTo("Platform Admin");
    }
}
