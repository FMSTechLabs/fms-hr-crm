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
    private final AuthProvisionService     authProvisionService;
    private final TenantUserProvisionService tenantUserProvisionService;
    private final TenantSchemaService       tenantSchemaService;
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
     * Creates a new tenant in TRIAL status, provisions its first TENANT_ADMIN in auth-service,
     * and publishes {@link AuditAction#TENANT_CREATED}.
     */
    @Transactional
    public TenantResponse createTenant(CreateTenantRequest request, String actor) {
        tenantValidator.validateUniqueName(request.name());

        var tenant = tenantMapper.toTenant(request);
        tenant = tenantRepository.save(tenant);
        log.info("Tenant created: id={}, name={}, plan={}", tenant.getId(), tenant.getName(), tenant.getPlan());
        tenantSchemaService.createSchema(tenant.getId());

        var adminUserId = authProvisionService.createFirstAdmin(tenant.getId(), request);
        tenantUserProvisionService.provisionAdminProfile(tenant.getId(), adminUserId,
                request.adminEmail(), request.adminFirstName(), request.adminLastName());
        tenant.setUserCount(1);
        tenantRepository.save(tenant);

        publisher.publishEvent(new PlatformAuditEvent(this, tenant.getId(), actor,
                AuditAction.TENANT_CREATED,
                "Tenant '" + tenant.getName() + "' created (plan=" + tenant.getPlan() + ")"));

        return tenantMapper.toResponse(tenant);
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
        tenant.setPlan(request.plan());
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
