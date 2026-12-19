package com.fms.hr_crm.platform.service;

import com.fms.hr_crm.platform.event.PlatformAuditEvent;
import com.fms.hr_crm.platform.mapper.TenantMapper;
import com.fms.hr_crm.platform.model.dto.CreateTenantRequest;
import com.fms.hr_crm.platform.model.dto.TenantResponse;
import com.fms.hr_crm.platform.model.dto.UpdateTenantRequest;
import com.fms.hr_crm.platform.model.entity.TenantStatus;
import com.fms.hr_crm.platform.model.enums.AuditAction;
import com.fms.hr_crm.platform.repository.TenantRepository;
import com.fms.hr_crm.platform.util.TenantHelper;
import com.fms.hr_crm.platform.validator.TenantValidator;
import com.fms.hr_crm.platform.billing.SubscriptionLifecycle;
import com.fms.hr_crm.platform.plan.PlanCatalogue;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Core tenant CRUD — create, read, update, delete.
 * Status transitions → {@link TenantStatusService}
 * Admin provisioning → {@link TenantAdminService}
 * Subscriptions      → {@link SubscriptionService}
 * License limits     → {@link LicenseService}
 * Dashboard stats    → {@link DashboardService}
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TenantService {

    private final TenantRepository         tenantRepository;
    private final TenantHelper             tenantHelper;
    private final TenantValidator          tenantValidator;
    private final TenantMapper             tenantMapper;
    private final TenantProvisioningService tenantProvisioningService;
    private final PlanCatalogue            planCatalogue;
    private final SubscriptionLifecycle    subscriptions;
    private final ApplicationEventPublisher publisher;

    /** Returns a single tenant by id. */
    public TenantResponse getTenant(UUID id) {
        log.debug("Fetching tenant id={}", id);
        return tenantMapper.toResponse(tenantHelper.findOrThrow(id));
    }

    /** Paginated, filterable list of all tenants. */
    public Page<TenantResponse> listTenants(String status, String search, int page, int size) {
        var pageable  = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        var statusEnum = (status != null && !status.isBlank()) ? TenantStatus.valueOf(status) : null;
        var term      = (search != null && !search.isBlank()) ? search : null;
        log.debug("Listing tenants — status={}, search={}, page={}", status, search, page);
        return tenantRepository.search(statusEnum, term, pageable).map(tenantMapper::toResponse);
    }

    /**
     * Creates a tenant and provisions it ({@link TenantProvisioningService}): its schema, first TENANT_ADMIN login and
     * profile, then TRIAL status. Not one transaction: each step commits on its own, so a failure leaves the tenant in
     * PROVISIONING_FAILED, visible and retryable, instead of half created. Publishes {@link AuditAction#TENANT_CREATED}.
     */
    public TenantResponse createTenant(CreateTenantRequest request, String actor) {
        tenantValidator.validateUniqueName(request.name());
        var plan = planCatalogue.require(request.plan());
        var now = LocalDateTime.now();

        var tenant = tenantProvisioningService.register(request,
                NewTenantDetails.backOffice(actor, t -> planCatalogue.applyTrial(t, plan, now)));
        subscriptions.startTrial(tenant);
        log.info("Tenant created: id={}, name={}, plan={}", tenant.getId(), tenant.getName(), tenant.getPlan());
        publisher.publishEvent(new PlatformAuditEvent(this, tenant.getId(), actor,
                AuditAction.TENANT_CREATED,
                "Tenant '" + tenant.getName() + "' created (plan=" + tenant.getPlan() + ")"));

        var provisioning = tenantProvisioningService.provision(tenant.getId());
        if (provisioning.failedStep() != null) {
            log.warn("Tenant {} created but provisioning failed at {}", tenant.getId(), provisioning.failedStep());
        }
        return tenantMapper.toResponse(tenantHelper.findOrThrow(tenant.getId()));
    }

    /** Updates the tenant name and plan. */
    @Transactional
    public TenantResponse updateTenant(UUID id, UpdateTenantRequest request, String actor) {
        var tenant  = tenantHelper.findOrThrow(id);
        var oldName = tenant.getName();

        if (!oldName.equals(request.name())) {
            tenantValidator.validateUniqueName(request.name());
        }

        tenant.setName(request.name());
        if (!tenant.getPlan().equals(request.plan())) {
            subscriptions.changePlan(id, request.plan(), actor);
        }
        tenantRepository.save(tenant);
        log.info("Tenant {} updated: name='{}' plan={}", id, request.name(), request.plan());

        publisher.publishEvent(new PlatformAuditEvent(this, id, actor,
                AuditAction.TENANT_UPDATED,
                "name: '" + oldName + "' → '" + request.name() + "', plan: " + request.plan()));

        return tenantMapper.toResponse(tenant);
    }

    /**
     * Permanently deletes a tenant. The tenant must be {@link TenantStatus#INACTIVE} first.
     */
    @Transactional
    public void deleteTenant(UUID id, String actor) {
        var tenant = tenantHelper.findOrThrow(id);
        tenantValidator.validateDeletion(tenant);

        // Publish before delete so the event carries tenant name
        publisher.publishEvent(new PlatformAuditEvent(this, id, actor,
                AuditAction.TENANT_DELETED,
                "Tenant '" + tenant.getName() + "' permanently deleted"));

        tenantRepository.delete(tenant);
        publisher.publishEvent(new com.fms.hr_crm.common.event.TenantStatusChangedEvent(id, "DELETED"));
        log.info("Tenant {} ('{}') permanently deleted", id, tenant.getName());
    }
}
