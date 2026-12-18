package com.fms.hr_crm.platform.service;

import com.fms.hr_crm.platform.mapper.TenantMapper;
import com.fms.hr_crm.platform.model.dto.CreateTenantRequest;
import com.fms.hr_crm.platform.model.dto.ProvisioningStatusResponse;
import com.fms.hr_crm.platform.model.entity.Tenant;
import com.fms.hr_crm.platform.plan.TestPlans;
import com.fms.hr_crm.platform.billing.SubscriptionLifecycle;
import com.fms.hr_crm.platform.repository.TenantRepository;
import com.fms.hr_crm.platform.util.TenantHelper;
import com.fms.hr_crm.platform.validator.TenantValidator;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class TenantServiceCreateTest {

    private final TenantHelper helper = mock(TenantHelper.class);
    private final TenantMapper mapper = mock(TenantMapper.class);
    private final TenantValidator validator = mock(TenantValidator.class);
    private final TenantProvisioningService provisioning = mock(TenantProvisioningService.class);
    private final TenantService service = new TenantService(mock(TenantRepository.class), helper, validator,
            mapper, provisioning, TestPlans.catalogue(TestPlans.starter()), mock(SubscriptionLifecycle.class),
            mock(ApplicationEventPublisher.class));

    @Test
    void createTenantRegistersThenProvisionsWithTheAdminPassword() {
        var request = new CreateTenantRequest("Acme", "STARTER", "admin@acme.local", "Asha", "A");
        var tenant = new Tenant();
        tenant.setId(UUID.randomUUID());
        tenant.setName("Acme");
        when(provisioning.register(eq(request), argThat(d -> "owner@x.local".equals(d.createdBy())))).thenReturn(tenant);
        when(provisioning.provision(tenant.getId())).thenReturn(new ProvisioningStatusResponse(
                tenant.getId(), "SUCCEEDED", "TRIAL", 1, null, null, "admin@acme.local", null, null, List.of()));
        when(helper.findOrThrow(tenant.getId())).thenReturn(tenant);

        service.createTenant(request, "owner@x.local");

        var order = inOrder(validator, provisioning, mapper);
        order.verify(validator).validateUniqueName("Acme");
        order.verify(provisioning).register(eq(request), any(NewTenantDetails.class));
        order.verify(provisioning).provision(tenant.getId());
        order.verify(mapper).toResponse(any(Tenant.class));
    }
}
