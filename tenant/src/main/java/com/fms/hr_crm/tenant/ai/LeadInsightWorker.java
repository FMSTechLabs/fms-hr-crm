package com.fms.hr_crm.tenant.ai;

import com.fms.hr_crm.common.tenant.TenantExecutor;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Runs AI lead scoring on its own small thread pool, never on a web request thread. Its own pool, so it neither
 * replaces Spring's task executor nor competes with email sending. A full queue drops the request; the lead keeps
 * QUEUED and can be asked again once it is stale.
 */
@Component
@Slf4j
public class LeadInsightWorker {

    private final TenantExecutor tenants;
    private final ObjectProvider<LeadInsightService> service;
    private final ExecutorService pool;

    public LeadInsightWorker(TenantExecutor tenants, ObjectProvider<LeadInsightService> service,
                             @Value("${app.ai.lead-scoring.threads:2}") int threads) {
        this.tenants = tenants;
        this.service = service;
        var count = new AtomicInteger();
        this.pool = new ThreadPoolExecutor(threads, threads, 60, TimeUnit.SECONDS, new LinkedBlockingQueue<>(200), r -> {
            var t = new Thread(r, "ai-lead-scoring-" + count.incrementAndGet());
            t.setDaemon(true);
            return t;
        });
    }

    public void submit(UUID tenantId, UUID leadId) {
        try {
            pool.execute(() -> {
                try {
                    tenants.callAs(tenantId, () -> {
                        service.getObject().run(tenantId, leadId);
                        return null;
                    });
                } catch (RuntimeException e) {
                    log.error("AI insight for lead {} in tenant {} crashed: {}", leadId, tenantId, e.toString());
                }
            });
        } catch (RejectedExecutionException e) {
            log.warn("AI insight queue full; lead {} in tenant {} not scored now", leadId, tenantId);
        }
    }

    /** On shutdown, lets running scores finish for a few seconds; queued ones stay QUEUED and can be asked again. */
    @PreDestroy
    void shutdown() throws InterruptedException {
        pool.shutdown();
        if (!pool.awaitTermination(10, TimeUnit.SECONDS)) {
            pool.shutdownNow();
        }
    }
}
