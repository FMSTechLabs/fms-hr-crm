package com.fms.hr_crm.tenancy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fms.hr_crm.support.PostgresTestContainer;
import com.fms.hr_crm.support.TestAccess;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Phase 7: schema switching under load. Many agencies, each in its own schema, write and read leads at the same
 * time through a small connection pool, so every connection serves many schemas in turn. Each agency must see
 * exactly its own leads. Timings are logged as a baseline (the numbers come from a laptop, not from Neon).
 */
@SpringBootTest(properties = "spring.datasource.hikari.maximum-pool-size=5")
@AutoConfigureMockMvc
@ActiveProfiles("pgtest")
@Import({PostgresTestContainer.class, TestAccess.class})
class ManyTenantsLoadIntegrationTest {

    private static final Logger log = LoggerFactory.getLogger(ManyTenantsLoadIntegrationTest.class);
    private static final int TENANTS = 30;
    private static final int LEADS_EACH = 5;
    private static final int THREADS = 12;

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired TestAccess access;

    private record Agency(UUID id, String bearer, String marker) {}

    @Test
    void manyAgenciesWorkingAtOnceEachSeeOnlyTheirOwnLeads() throws Exception {
        long start = System.nanoTime();
        List<Agency> agencies = new ArrayList<>();
        for (int i = 0; i < TENANTS; i++) {
            var id = access.newTenant();
            agencies.add(new Agency(id, access.bearer("TENANT_ADMIN", id), "load" + i + "x" + UUID.randomUUID().toString().substring(0, 6)));
        }
        long provisionedMs = (System.nanoTime() - start) / 1_000_000;

        List<Long> latencies = Collections.synchronizedList(new ArrayList<>());
        List<Callable<Void>> work = new ArrayList<>();
        for (var agency : agencies) {
            for (int n = 0; n < LEADS_EACH; n++) {
                int lead = n;
                work.add(() -> {
                    timed(latencies, () -> mvc.perform(post("/api/tenant/agent/leads").header("Authorization", agency.bearer())
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"firstName\":\"" + agency.marker() + "\",\"lastName\":\"L" + lead
                                            + "\",\"phone\":\"98765" + String.format("%05d", lead) + "\",\"source\":\"Load\"}"))
                            .andReturn().getResponse().getStatus() == 201);
                    timed(latencies, () -> mvc.perform(get("/api/tenant/agent/leads").header("Authorization", agency.bearer()))
                            .andReturn().getResponse().getStatus() == 200);
                    return null;
                });
            }
        }
        Collections.shuffle(work);
        long loadStart = System.nanoTime();
        var pool = Executors.newFixedThreadPool(THREADS);
        try {
            for (var f : pool.invokeAll(work, 5, TimeUnit.MINUTES)) {
                f.get();
            }
        } finally {
            pool.shutdownNow();
        }
        long loadMs = (System.nanoTime() - loadStart) / 1_000_000;

        for (var agency : agencies) {
            JsonNode leads = json.readTree(mvc.perform(get("/api/tenant/agent/leads").header("Authorization", agency.bearer()))
                    .andReturn().getResponse().getContentAsString());
            assertThat(leads).hasSize(LEADS_EACH);
            leads.forEach(l -> assertThat(l.get("firstName").asText()).isEqualTo(agency.marker()));
        }

        var sorted = latencies.stream().sorted().toList();
        long p50 = sorted.get(sorted.size() / 2);
        long p95 = sorted.get((int) (sorted.size() * 0.95));
        log.info("Load baseline: {} agencies provisioned in {} ms; {} requests on {} threads, pool 5, in {} ms "
                        + "({} req/s), p50 {} ms, p95 {} ms, max {} ms",
                TENANTS, provisionedMs, sorted.size(), THREADS, loadMs, sorted.size() * 1000L / Math.max(loadMs, 1),
                p50, p95, sorted.get(sorted.size() - 1));
        assertThat(sorted).hasSize(TENANTS * LEADS_EACH * 2);
    }

    private interface Request {
        boolean ok() throws Exception;
    }

    private static void timed(List<Long> latencies, Request request) throws Exception {
        long t = System.nanoTime();
        boolean ok = request.ok();
        latencies.add((System.nanoTime() - t) / 1_000_000);
        assertThat(ok).as("request succeeded").isTrue();
    }
}
