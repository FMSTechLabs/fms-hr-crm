package com.fms.hr_crm.tenancy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fms.hr_crm.auth.entity.MembershipStatus;
import com.fms.hr_crm.auth.entity.TenantMembership;
import com.fms.hr_crm.auth.repository.TenantMembershipRepository;
import com.fms.hr_crm.auth.repository.UserRepository;
import com.fms.hr_crm.auth.service.MembershipService;
import com.fms.hr_crm.common.tenant.TenantExecutor;
import com.fms.hr_crm.common.tenant.TenantSchemas;
import com.fms.hr_crm.support.PostgresTestContainer;
import com.fms.hr_crm.support.TestAccess;
import com.fms.hr_crm.tenant.model.entity.Lead;
import com.fms.hr_crm.tenant.repository.LeadRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Step 1.8: the multi-tenancy cases of the SaaS requirements (§21), on real PostgreSQL with two provisioned tenants,
 * each in its own schema. The pool has only two connections, so every connection is reused across tenants.
 */
@SpringBootTest(properties = "spring.datasource.hikari.maximum-pool-size=2")
@AutoConfigureMockMvc
@ActiveProfiles("pgtest")
@Import({PostgresTestContainer.class, TestAccess.class})
class TenantIsolationIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired TestAccess access;
    @Autowired DataSource dataSource;
    @Autowired TenantExecutor tenantExecutor;
    @Autowired LeadRepository leadRepository;
    @Autowired UserRepository userRepository;
    @Autowired MembershipService membershipService;
    @Autowired TenantMembershipRepository membershipRepository;
    @Autowired TransactionTemplate transactions;

    private UUID tenantA;
    private UUID tenantB;
    private String agentA;
    private String agentB;
    private String adminA;
    private String adminB;
    private Records a;
    private Records b;

    /** Ids of one tenant's records, all created through the API. */
    private record Records(String lead, String client, String property, String deal, String task, String note,
                           String team, String office, String voiceProvider) {}

    @BeforeEach
    void twoTenantsWithData() throws Exception {
        tenantA = access.newTenant();
        tenantB = access.newTenant();
        agentA = access.bearer("TENANT_AGENT", tenantA);
        agentB = access.bearer("TENANT_AGENT", tenantB);
        adminA = access.bearer("TENANT_ADMIN", tenantA);
        adminB = access.bearer("TENANT_ADMIN", tenantB);
        a = records(agentA, adminA, "Asha");
        b = records(agentB, adminB, "Bina");
    }

    // 1, 2
    @Test
    void eachTenantSeesItsOwnRecords() throws Exception {
        assertThat(body(get("/api/tenant/agent/leads"), agentA)).contains("Asha").doesNotContain("Bina");
        assertThat(body(get("/api/tenant/agent/leads"), agentB)).contains("Bina").doesNotContain("Asha");
        assertThat(body(get("/api/tenant/admin/leads"), adminA)).contains(a.lead()).doesNotContain(b.lead());
        assertThat(body(get("/api/tenant/admin/clients"), adminB)).contains(b.client()).doesNotContain(a.client());
        expect(get("/api/tenant/agent/leads/" + a.lead()), agentA, 200);
        expect(get("/api/tenant/agent/deals/" + b.deal()), agentB, 200);
    }

    // 3
    @Test
    void tenantACannotReadTenantBRecords() throws Exception {
        for (var url : List.of("/api/tenant/agent/leads/" + b.lead(), "/api/tenant/agent/clients/" + b.client(),
                "/api/tenant/agent/properties/" + b.property(), "/api/tenant/agent/deals/" + b.deal(),
                "/api/tenant/agent/tasks/" + b.task())) {
            expect(get(url), agentA, 404);
        }
        expect(get("/api/tenant/voice/providers/" + b.voiceProvider()), adminA, 404);
        assertThat(body(get("/api/tenant/agent/notes").param("entityType", "LEAD").param("entityId", b.lead()), agentA))
                .doesNotContain(b.note());
        assertThat(body(get("/api/tenant/admin/teams"), adminA)).doesNotContain(b.team());
    }

    // 4
    @Test
    void tenantACannotUpdateTenantBRecords() throws Exception {
        expect(json(put("/api/tenant/agent/leads/" + b.lead()), "{\"firstName\":\"Hacked\"}"), agentA, 404);
        expect(json(put("/api/tenant/agent/properties/" + b.property()), "{\"title\":\"Hacked\"}"), agentA, 404);
        expect(json(put("/api/tenant/agent/tasks/" + b.task()), "{\"title\":\"Hacked\"}"), agentA, 404);
        expect(json(put("/api/tenant/agent/deals/" + b.deal()), "{\"salePrice\":1}"), agentA, 404);
        expect(json(put("/api/tenant/admin/teams/" + b.team()), "{\"name\":\"Hacked\"}"), adminA, 404);
        expect(json(patch("/api/tenant/admin/leads/" + b.lead() + "/assign"),
                "{\"agentId\":\"" + UUID.randomUUID() + "\"}"), adminA, 404);

        assertThat(body(get("/api/tenant/agent/leads/" + b.lead()), agentB)).contains("Bina").doesNotContain("Hacked");
        assertThat(body(get("/api/tenant/admin/teams"), adminB)).doesNotContain("Hacked");
    }

    // 5
    @Test
    void tenantACannotDeleteTenantBRecords() throws Exception {
        expect(delete("/api/tenant/agent/notes/" + b.note()), agentA, 404);
        expect(delete("/api/tenant/admin/teams/" + b.team()), adminA, 404);
        expect(delete("/api/tenant/admin/settings/offices/" + b.office()), adminA, 404);
        expect(delete("/api/tenant/voice/providers/" + b.voiceProvider()), adminA, 404);

        assertThat(body(get("/api/tenant/agent/notes").param("entityType", "LEAD").param("entityId", b.lead()), agentB))
                .contains(b.note());
        assertThat(body(get("/api/tenant/admin/teams"), adminB)).contains(b.team());
        assertThat(body(get("/api/tenant/admin/settings/offices"), adminB)).contains(b.office());
        expect(get("/api/tenant/voice/providers/" + b.voiceProvider()), adminB, 200);
    }

    // 6
    @Test
    void aTenantIdInTheRequestIsIgnored() throws Exception {
        var forged = get("/api/tenant/agent/leads").param("tenantId", tenantB.toString())
                .header("X-Tenant-Id", tenantB.toString());
        assertThat(body(forged, agentA)).contains("Asha").doesNotContain("Bina");

        var created = body(json(post("/api/tenant/agent/leads").param("tenantId", tenantB.toString()),
                "{\"firstName\":\"Smuggled\",\"phone\":\"9000000099\",\"tenantId\":\"" + tenantB + "\"}"), agentA, 201);
        assertThat(created).contains(tenantA.toString()).doesNotContain(tenantB.toString());
        assertThat(body(get("/api/tenant/agent/leads"), agentB)).doesNotContain("Smuggled");
    }

    // 7
    @Test
    void aSchemaNameInTheRequestIsIgnored() throws Exception {
        var schemaB = TenantSchemas.forTenant(tenantB);
        var forged = get("/api/tenant/agent/leads").param("schema", schemaB).header("X-Tenant-Schema", schemaB);
        assertThat(body(forged, agentA)).contains("Asha").doesNotContain("Bina");
        expect(get("/api/tenant/agent/leads/" + b.lead()).param("schema", schemaB), agentA, 404);
    }

    // 8
    @Test
    void concurrentRequestsOfTwoTenantsNeverMix() throws Exception {
        var pool = Executors.newFixedThreadPool(8);
        try {
            List<Callable<String>> calls = new ArrayList<>();
            for (int i = 0; i < 40; i++) {
                var tenantIsA = i % 2 == 0;
                calls.add(() -> {
                    var listing = body(get("/api/tenant/agent/leads"), tenantIsA ? agentA : agentB);
                    var own = tenantIsA ? "Asha" : "Bina";
                    var other = tenantIsA ? "Bina" : "Asha";
                    return listing.contains(own) && !listing.contains(other) ? "ok" : "LEAK: " + listing;
                });
            }
            for (var result : pool.invokeAll(calls, 2, TimeUnit.MINUTES)) {
                assertThat(result.get()).isEqualTo("ok");
            }
        } finally {
            pool.shutdownNow();
        }
    }

    // 9
    @Test
    void aReusedConnectionNeverKeepsATenantsSchema() throws Exception {
        for (int i = 0; i < 6; i++) {
            body(get("/api/tenant/agent/leads"), i % 2 == 0 ? agentA : agentB);
        }
        // both pooled connections have served both tenants by now
        for (int i = 0; i < 2; i++) {
            try (var connection = dataSource.getConnection(); var statement = connection.createStatement();
                 var result = statement.executeQuery("select current_schema()")) {
                result.next();
                assertThat(result.getString(1)).doesNotStartWith("tenant_");
            }
        }
        // and work outside a tenant runs in the empty fallback schema: it cannot reach any tenant's table
        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> transactions.execute(status -> leadRepository.count()))
                .hasMessageContaining("does not exist");
    }

    // 10
    @Test
    void backgroundWorkRunsInTheRightTenant() throws Exception {
        List<String> seenByA = tenantExecutor.callAs(tenantA, () -> transactions.execute(status ->
                leadRepository.findAll().stream().map(Lead::getFirstName).toList()));
        List<String> seenByB = tenantExecutor.callAs(tenantB, () -> transactions.execute(status ->
                leadRepository.findAll().stream().map(Lead::getFirstName).toList()));
        assertThat(seenByA).containsExactly("Asha");
        assertThat(seenByB).containsExactly("Bina");
        // the voice job worker visits tenants the same way: VoiceJobWorkerTest, VoiceCallFlowIntegrationTest
    }

    // 11
    @Test
    void suspendingATenantBlocksItsUsers() throws Exception {
        var platformAdmin = access.platformUser("PLATFORM_ADMIN").bearer();
        expect(put("/api/platform/tenants/" + tenantA + "/suspend"), platformAdmin, 200);

        expect(get("/api/tenant/agent/leads"), agentA, 401);
        expect(get("/api/tenant/admin/leads"), adminA, 401);
        expect(get("/api/tenant/agent/leads"), agentB, 200);
    }

    // 12
    @Test
    void deactivatingAMembershipBlocksTheUser() throws Exception {
        var login = access.tenantUser("TENANT_AGENT", tenantA);
        expect(get("/api/tenant/agent/leads"), login.bearer(), 200);

        membershipService.setStatus(userRepository.findById(login.userId()).orElseThrow(), MembershipStatus.DEACTIVATED);

        expect(get("/api/tenant/agent/leads"), login.bearer(), 401);
        expect(get("/api/tenant/agent/leads"), agentA, 200);
    }

    // 13
    @Test
    void aUserOfTwoTenantsOnlyReachesTheMembershipOfTheirSession() throws Exception {
        var login = access.tenantUser("TENANT_AGENT", tenantA);
        var membershipInB = new TenantMembership();
        membershipInB.setUserId(login.userId());
        membershipInB.setTenantId(tenantB);
        membershipInB.setRole(com.fms.hr_crm.common.model.UserRole.TENANT_AGENT);
        membershipInB.setStatus(MembershipStatus.ACTIVE);
        membershipRepository.save(membershipInB);

        // the session was opened for tenant A: B's data stays out of reach, whatever the request says
        assertThat(body(get("/api/tenant/agent/leads").param("tenantId", tenantB.toString()), login.bearer()))
                .doesNotContain("Bina");
        expect(get("/api/tenant/agent/leads/" + b.lead()), login.bearer(), 404);

        // the active membership in B does not keep a session of A alive
        membershipService.setStatus(userRepository.findById(login.userId()).orElseThrow(), MembershipStatus.SUSPENDED);
        expect(get("/api/tenant/agent/leads"), login.bearer(), 401);
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private Records records(String agent, String admin, String name) throws Exception {
        var phone = "9" + String.format("%09d", Math.abs(name.hashCode()) % 1_000_000_000);
        var lead = id(body(json(post("/api/tenant/agent/leads"),
                "{\"firstName\":\"" + name + "\",\"phone\":\"" + phone + "\"}"), agent, 201));
        var client = id(body(json(post("/api/tenant/agent/clients"), "{\"firstName\":\"" + name + "\"}"), agent, 201));
        var property = id(body(json(post("/api/tenant/agent/properties"),
                "{\"title\":\"" + name + " villa\",\"category\":\"RESIDENTIAL\"}"), agent, 201));
        var deal = id(body(json(post("/api/tenant/agent/deals"),
                "{\"propertyId\":\"" + property + "\",\"clientId\":\"" + client + "\"}"), agent, 201));
        var task = id(body(json(post("/api/tenant/agent/tasks"), "{\"title\":\"Call " + name + "\"}"), agent, 201));
        var note = id(body(json(post("/api/tenant/agent/notes"),
                "{\"entityType\":\"LEAD\",\"entityId\":\"" + lead + "\",\"content\":\"" + name + " note\"}"), agent, 201));
        var team = id(body(json(post("/api/tenant/admin/teams"), "{\"name\":\"" + name + " team\"}"), admin, 201));
        var office = id(body(json(post("/api/tenant/admin/settings/offices"), "{\"name\":\"" + name + " office\"}"),
                admin, 201));
        var provider = id(body(json(post("/api/tenant/voice/providers"), """
                {"name":"Sandbox","providerType":"MOCK","webhookSecretRef":"VOICE_TEST_WEBHOOK_SECRET",
                 "enabled":true,"defaultConfig":true}
                """), admin, 201));
        return new Records(lead, client, property, deal, task, note, team, office, provider);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String content) {
        return request.contentType(MediaType.APPLICATION_JSON).content(content);
    }

    private void expect(MockHttpServletRequestBuilder request, String bearer, int status) throws Exception {
        mockMvc.perform(request.header("Authorization", bearer)).andExpect(status().is(status));
    }

    private String body(MockHttpServletRequestBuilder request, String bearer) throws Exception {
        return body(request, bearer, 200);
    }

    private String body(MockHttpServletRequestBuilder request, String bearer, int status) throws Exception {
        return mockMvc.perform(request.header("Authorization", bearer)).andExpect(status().is(status))
                .andReturn().getResponse().getContentAsString();
    }

    private String id(String json) throws Exception {
        return objectMapper.readTree(json).get("id").asText();
    }
}
