package com.fms.hr_crm.platform.service;

import com.fms.hr_crm.common.event.TenantStatusChangedEvent;
import com.fms.hr_crm.platform.event.PlatformAuditEvent;
import com.fms.hr_crm.platform.mapper.TenantMapper;
import com.fms.hr_crm.platform.model.dto.TenantResponse;
import com.fms.hr_crm.platform.model.entity.Tenant;
import com.fms.hr_crm.platform.model.entity.TenantStatus;
import com.fms.hr_crm.platform.model.enums.AuditAction;
import com.fms.hr_crm.platform.repository.TenantRepository;
import com.fms.hr_crm.platform.util.TenantHelper;
import com.fms.hr_crm.platform.validator.TenantValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Handles all tenant status transitions: activate, suspend, deactivate.
 * All three public methods delegate to a single private {@link #changeStatus} method,
 * eliminating ~40 lines of duplicated save-audit-return logic.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TenantStatusService {

    private final TenantRepository         tenantRepository;
    private final TenantHelper             tenantHelper;
    private final TenantValidator          tenantValidator;
    private final TenantMapper             tenantMapper;
    private final ApplicationEventPublisher publisher;

    @Transactional
    public TenantResponse activate(UUID id, String actor) {
        return changeStatus(id, TenantStatus.ACTIVE, actor, AuditAction.TENANT_ACTIVATED);
    }

    @Transactional
    public TenantResponse suspend(UUID id, String actor) {
        return changeStatus(id, TenantStatus.SUSPENDED, actor, AuditAction.TENANT_SUSPENDED);
    }

    @Transactional
    public TenantResponse deactivate(UUID id, String actor) {
        return changeStatus(id, TenantStatus.INACTIVE, actor, AuditAction.TENANT_DEACTIVATED);
    }

    // ── core ─────────────────────────────────────────────────────────────────

    /**
     * Single method that handles every status transition.
     * Validates the transition, persists the new status, clears/sets suspended_at,
     * and publishes an audit event — all in one place.
     */
    private TenantResponse changeStatus(UUID id, TenantStatus newStatus,
                                         String actor, AuditAction auditAction) {
        var tenant = tenantHelper.findOrThrow(id);
        tenantValidator.validateStatusTransition(tenant.getStatus(), newStatus);

        applyStatusSideEffects(tenant, newStatus);
        tenant.setStatus(newStatus);
        tenantRepository.save(tenant);

        log.info("Tenant {} ('{}') status changed: {} → {}", id, tenant.getName(), tenant.getStatus(), newStatus);

        publisher.publishEvent(new TenantStatusChangedEvent(id, newStatus.name()));
        publisher.publishEvent(new PlatformAuditEvent(this, id, actor, auditAction,
                "Tenant '" + tenant.getName() + "' → " + newStatus.name()));

        return tenantMapper.toResponse(tenant);
    }

    /** Applies side effects tied to specific target statuses. */
    private void applyStatusSideEffects(Tenant tenant, TenantStatus newStatus) {
        if (newStatus == TenantStatus.SUSPENDED) {
            tenant.setSuspendedAt(LocalDateTime.now());
        } else if (newStatus == TenantStatus.ACTIVE) {
            tenant.setSuspendedAt(null);
        }
    }
}
