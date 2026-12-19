package com.fms.hr_crm.platform.validator;

import com.fms.hr_crm.platform.model.entity.Tenant;
import com.fms.hr_crm.platform.model.entity.TenantStatus;
import com.fms.hr_crm.platform.repository.TenantRepository;
import org.springframework.stereotype.Component;

/**
 * Centralises all tenant business-rule validation.
 * Throws {@link IllegalArgumentException} for bad input,
 * {@link IllegalStateException} for invalid state transitions.
 */
@Component
public class TenantValidator {

    private final TenantRepository tenantRepository;

    public TenantValidator(TenantRepository tenantRepository) {
        this.tenantRepository = tenantRepository;
    }

    /**
     * Validates that the tenant name is not already taken.
     * Ignores the current name of a tenant being updated (pass {@code excludeId} to skip it).
     */
    public void validateUniqueName(String name) {
        if (tenantRepository.existsByName(name)) {
            throw new IllegalArgumentException("Tenant name '" + name + "' is already taken");
        }
    }

    /**
     * Validates that a status transition is not a no-op.
     * Fine-grained allowed-transition rules can be added here if needed.
     */
    public void validateStatusTransition(TenantStatus current, TenantStatus target) {
        if (current == TenantStatus.PROVISIONING) {
            throw new IllegalStateException("Tenant is still being provisioned");
        }
        if (current == TenantStatus.PROVISIONING_FAILED && target != TenantStatus.INACTIVE) {
            throw new IllegalStateException("Tenant provisioning failed: retry it, or deactivate the tenant");
        }
        if (target == TenantStatus.PROVISIONING || target == TenantStatus.PROVISIONING_FAILED) {
            throw new IllegalStateException("Provisioning states are set by provisioning only");
        }
        if (current == target) {
            throw new IllegalStateException(
                    "Tenant status is already " + target.name().toLowerCase());
        }
    }

    /** A tenant may only be permanently deleted when its status is INACTIVE. */
    public void validateDeletion(Tenant tenant) {
        if (tenant.getStatus() != TenantStatus.INACTIVE) {
            throw new IllegalStateException(
                    "Tenant must be INACTIVE before deletion. Current status: " + tenant.getStatus());
        }
    }
}
