package com.fms.hr_crm.platform.billing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fms.hr_crm.platform.repository.TenantRepository;
import com.fms.hr_crm.support.BillingMailbox;
import com.fms.hr_crm.support.TestAccess;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Scenario D with manual UPI: trial, choose a plan, invoice with GST, UPI instructions, UTR reported, staff confirm,
 * subscription active, invoice emailed; a UTR can't be used twice; unpaid renewals follow the grace policy and a
 * suspended agency is read-only until it pays.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@Import({TestAccess.class, BillingMailbox.class})
class BillingScenarioIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired TestAccess access;
    @Autowired BillingMailbox mailbox;
    @Autowired TenantRepository tenantRepository;
    @Autowired SubscriptionRepository subscriptionRepository;
    @Autowired SubscriptionLifecycle lifecycle;
    @Autowired SubscriptionAccessCache accessCache;
    @Autowired TransactionTemplate transactions;

    private UUID trialTenant(String email) {
        var id = access.newTenant();
        transactions.executeWithoutResult(s -> {
            var tenant = tenantRepository.findById(id).orElseThrow();
            tenant.setCountry("India");
            tenant.setAdminEmail(email);
            tenant.setPlan("STARTER");
            tenant.setSubscriptionExpiresAt(LocalDateTime.now().plusDays(14));
            lifecycle.startTrial(tenantRepository.save(tenant));
        });
        return id;
    }

    private static String utr() {
        return String.valueOf(100_000_000_000L + (long) (Math.random() * 899_999_999_999L));
    }

    @Test
    void trialToPaidWithManualUpi() throws Exception {
        var email = "owner-" + UUID.randomUUID() + "@billing.local";
        var tenantId = trialTenant(email);
        var owner = access.bearer("TENANT_OWNER", tenantId);
        var finance = access.platformUser("PLATFORM_FINANCE").bearer();

        json(mockMvc.perform(get("/api/tenant/billing/overview").header("Authorization", owner))
                .andExpect(jsonPath("$.subscription.status").value("TRIAL"))
                .andExpect(jsonPath("$.openInvoice").doesNotExist()));

        // upgrade: invoice with 18% GST for India, UPI link to pay it
        var invoice = json(post(owner, "/api/tenant/billing/plan", Map.of("plan", "PROFESSIONAL", "billingCycle", "MONTHLY"))
                .andExpect(status().isOk()));
        assertThat(invoice.get("total").decimalValue()).isEqualByComparingTo("2948.82");
        assertThat(invoice.get("taxName").asText()).isEqualTo("GST");
        assertThat(mailbox.to(email)).anyMatch(e -> e.subject().startsWith("Invoice ") && e.attachments().size() == 1);
        var invoiceId = invoice.get("id").asText();
        mockMvc.perform(get("/api/tenant/billing/overview").header("Authorization", owner))
                .andExpect(jsonPath("$.instructions.paymentLink").value(org.hamcrest.Matchers.startsWith("upi://pay?pa=")))
                .andExpect(jsonPath("$.instructions.showQr").value(true));

        // the customer reports the UTR; a second report while it is checked is refused
        var reference = utr();
        post(owner, "/api/tenant/billing/invoices/" + invoiceId + "/payments",
                Map.of("reference", reference, "paidOn", LocalDate.now().toString())).andExpect(status().isOk());
        post(owner, "/api/tenant/billing/invoices/" + invoiceId + "/payments",
                Map.of("reference", utr(), "paidOn", LocalDate.now().toString())).andExpect(status().isConflict());

        // the same UTR can't pay another agency's invoice
        var otherEmail = "other-" + UUID.randomUUID() + "@billing.local";
        var other = trialTenant(otherEmail);
        var otherOwner = access.bearer("TENANT_OWNER", other);
        var otherInvoice = json(post(otherOwner, "/api/tenant/billing/plan", Map.of("plan", "STARTER"))).get("id").asText();
        post(otherOwner, "/api/tenant/billing/invoices/" + otherInvoice + "/payments",
                Map.of("reference", reference, "paidOn", LocalDate.now().toString())).andExpect(status().isConflict());

        // staff confirm it
        var queue = json(mockMvc.perform(get("/api/platform/billing/payments").header("Authorization", finance)));
        String paymentId = null;
        for (var p : queue) {
            if (p.get("payment").get("reference").asText().equals(reference)) paymentId = p.get("payment").get("id").asText();
        }
        assertThat(paymentId).isNotNull();
        post(finance, "/api/platform/billing/payments/" + paymentId + "/confirm", Map.of()).andExpect(status().isOk());
        post(finance, "/api/platform/billing/payments/" + paymentId + "/confirm", Map.of()).andExpect(status().isOk());

        mockMvc.perform(get("/api/tenant/billing/overview").header("Authorization", owner))
                .andExpect(jsonPath("$.subscription.status").value("ACTIVE"))
                .andExpect(jsonPath("$.subscription.planCode").value("PROFESSIONAL"))
                .andExpect(jsonPath("$.openInvoice").doesNotExist());
        mockMvc.perform(get("/api/tenant/billing/invoices").header("Authorization", owner))
                .andExpect(jsonPath("$[0].status").value("PAID"));
        assertThat(mailbox.to(email)).anyMatch(e -> e.subject().startsWith("Payment received"));
        assertThat(tenantRepository.findById(tenantId).orElseThrow().getMaxRecruiters()).isEqualTo(15);

        var pdf = mockMvc.perform(get("/api/tenant/billing/invoices/" + invoiceId + "/pdf").header("Authorization", owner))
                .andExpect(status().isOk()).andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(pdf, 0, 4)).isEqualTo("%PDF");
        // another agency can't read it
        mockMvc.perform(get("/api/tenant/billing/invoices/" + invoiceId + "/pdf").header("Authorization", otherOwner))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unpaidRenewalFollowsTheGracePolicyAndSuspendedIsReadOnly() throws Exception {
        var email = "late-" + UUID.randomUUID() + "@billing.local";
        var tenantId = trialTenant(email);
        var owner = access.bearer("TENANT_OWNER", tenantId);
        var finance = access.platformUser("PLATFORM_FINANCE").bearer();
        var admin = access.platformUser("PLATFORM_ADMIN").bearer();
        lifecycle.extend(tenantId, 1, "test");

        // the paid period ended: renewal invoice issued, past due with grace
        shift(tenantId, s -> s.setCurrentPeriodEnd(LocalDateTime.now().minusHours(1)));
        post(admin, "/api/platform/billing/run-daily", Map.of()).andExpect(status().isOk());
        var overview = json(mockMvc.perform(get("/api/tenant/billing/overview").header("Authorization", owner)));
        assertThat(overview.get("subscription").get("status").asText()).isEqualTo("PAST_DUE");
        var renewal = overview.get("openInvoice").get("id").asText();
        assertThat(overview.get("openInvoice").get("purpose").asText()).isEqualTo("RENEWAL");

        // grace over, but a payment is being checked: still full access
        shift(tenantId, s -> s.setGraceEndsAt(LocalDateTime.now().minusHours(1)));
        post(owner, "/api/tenant/billing/invoices/" + renewal + "/payments",
                Map.of("reference", utr(), "paidOn", LocalDate.now().toString())).andExpect(status().isOk());
        post(admin, "/api/platform/billing/run-daily", Map.of());
        assertThat(subscriptionStatus(tenantId)).isEqualTo(SubscriptionStatus.PAST_DUE);

        // staff reject it: suspended, read-only
        var paymentId = json(mockMvc.perform(get("/api/platform/billing/payments").header("Authorization", finance)))
                .findValues("payment").stream().filter(p -> p.get("invoiceId").asText().equals(renewal))
                .findFirst().orElseThrow().get("id").asText();
        post(finance, "/api/platform/billing/payments/" + paymentId + "/reject", Map.of("reason", "Not in the statement"))
                .andExpect(status().isOk());
        assertThat(mailbox.to(email)).anyMatch(e -> e.subject().startsWith("We could not confirm"));
        post(admin, "/api/platform/billing/run-daily", Map.of());
        assertThat(subscriptionStatus(tenantId)).isEqualTo(SubscriptionStatus.SUSPENDED);

        post(owner, "/api/tenant/agent/leads", Map.of("firstName", "L", "phone", "1"))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.error").value("SUBSCRIPTION_READ_ONLY"));
        mockMvc.perform(get("/api/tenant/agent/leads").header("Authorization", owner)).andExpect(status().isOk());

        // paying restores it
        post(owner, "/api/tenant/billing/invoices/" + renewal + "/payments",
                Map.of("reference", utr(), "paidOn", LocalDate.now().toString())).andExpect(status().isOk());
        var second = json(mockMvc.perform(get("/api/platform/billing/payments").header("Authorization", finance)))
                .findValues("payment").stream().filter(p -> p.get("invoiceId").asText().equals(renewal))
                .findFirst().orElseThrow().get("id").asText();
        post(finance, "/api/platform/billing/payments/" + second + "/confirm", Map.of()).andExpect(status().isOk());
        assertThat(subscriptionStatus(tenantId)).isEqualTo(SubscriptionStatus.ACTIVE);
        post(owner, "/api/tenant/agent/leads", Map.of("firstName", "L", "phone", "1")).andExpect(status().isCreated());
    }

    @Test
    void onlyOwnersCancelAndFinanceStaffVerify() throws Exception {
        var tenantId = trialTenant("c-" + UUID.randomUUID() + "@billing.local");
        var financeUser = access.bearer("FINANCE_USER", tenantId);
        var agent = access.bearer("SALES_AGENT", tenantId);
        post(financeUser, "/api/tenant/billing/cancel", Map.of()).andExpect(status().isForbidden());
        post(agent, "/api/tenant/billing/plan", Map.of("plan", "STARTER")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/platform/billing/payments")
                .header("Authorization", access.platformUser("PLATFORM_SUPPORT").bearer())).andExpect(status().isForbidden());

        var owner = access.bearer("TENANT_OWNER", tenantId);
        post(owner, "/api/tenant/billing/cancel", Map.of()).andExpect(jsonPath("$.status").value("CANCELLED"));
        post(owner, "/api/tenant/billing/resume", Map.of()).andExpect(jsonPath("$.status").value("TRIAL"));
    }

    @Test
    void planLimitsBlockAddingMoreAndUsageIsMetered() throws Exception {
        var tenantId = trialTenant("l-" + UUID.randomUUID() + "@billing.local"); // Starter: 1 team, no custom roles
        var owner = access.bearer("TENANT_OWNER", tenantId);

        post(owner, "/api/tenant/admin/teams", Map.of("name", "Sales")).andExpect(status().is2xxSuccessful());
        post(owner, "/api/tenant/admin/teams", Map.of("name", "Second"))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.error").value("PLAN_LIMIT"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("allows 1 teams")));
        post(owner, "/api/tenant/admin/roles", Map.of("name", "Read-only agent", "baseRole", "AGENT",
                "permissions", java.util.List.of("LEADS_VIEW")))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Custom roles")));

        mockMvc.perform(get("/api/tenant/billing/usage").header("Authorization", owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.key=='TEAMS')].used").value(1))
                .andExpect(jsonPath("$[?(@.key=='TEAMS')].warning").value(true));

        var finance = access.platformUser("PLATFORM_FINANCE").bearer();
        post(finance, "/api/platform/billing/run-daily", Map.of()).andExpect(status().isOk());
        post(finance, "/api/platform/billing/run-daily", Map.of()).andExpect(status().isOk()); // same day: one row
        var report = json(mockMvc.perform(get("/api/platform/billing/usage").header("Authorization", finance))
                .andExpect(status().isOk()));
        var rows = new java.util.ArrayList<JsonNode>();
        report.forEach(r -> { if (r.get("tenantId").asText().equals(tenantId.toString())) rows.add(r); });
        assertThat(rows).singleElement().satisfies(r -> {
            assertThat(r.get("teams").asLong()).isEqualTo(1);
            assertThat(r.get("planCode").asText()).isEqualTo("STARTER");
            assertThat(r.get("limits").get("maxTeams").asInt()).isEqualTo(1);
        });
        mockMvc.perform(get("/api/platform/billing/usage/" + tenantId).header("Authorization", finance))
                .andExpect(jsonPath("$.length()").value(1));
    }

    private void shift(UUID tenantId, java.util.function.Consumer<Subscription> change) {
        transactions.executeWithoutResult(t -> {
            var s = subscriptionRepository.findByTenantId(tenantId).orElseThrow();
            change.accept(s);
            subscriptionRepository.save(s);
        });
        accessCache.evict(tenantId);
    }

    private SubscriptionStatus subscriptionStatus(UUID tenantId) {
        return subscriptionRepository.findByTenantId(tenantId).orElseThrow().getStatus();
    }

    private ResultActions post(String bearer, String url, Object body) throws Exception {
        return mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(url)
                .header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }

    private JsonNode json(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }
}
