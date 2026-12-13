package com.fms.hr_crm.platform.service;

import com.fms.hr_crm.platform.model.dto.AuditLogResponse;
import com.fms.hr_crm.platform.model.entity.AuditLog;
import com.fms.hr_crm.platform.repository.AuditLogRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Records and retrieves platform audit events.
 */
@Service
@Slf4j
public class AuditService {

    private final AuditLogRepository auditLogRepository;

    public AuditService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    /**
     * Appends a new audit entry. Call this from service methods after successful mutations.
     *
     * @param tenantId   affected tenant, or null for platform-level actions
     * @param actorEmail email of the platform user performing the action
     * @param action     short action code, e.g. TENANT_CREATED
     * @param details    human-readable description
     */
    public void log(UUID tenantId, String actorEmail, String action, String details) {
        var entry = new AuditLog();
        entry.setTenantId(tenantId);
        entry.setActorEmail(actorEmail);
        entry.setAction(action);
        entry.setDetails(details);
        auditLogRepository.save(entry);
        log.debug("Audit: [{}] {} — {}", action, actorEmail, details);
    }

    /**
     * Returns a paginated list of audit logs, optionally filtered by tenant and/or action.
     */
    public Page<AuditLogResponse> getAuditLogs(UUID tenantId, String action, int page, int size) {
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        log.debug("Fetching audit logs — tenantId={}, action={}, page={}", tenantId, action, page);
        return auditLogRepository.search(tenantId, action, pageable).map(AuditLogResponse::from);
    }
}
