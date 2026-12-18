package com.fms.hr_crm.platform.service;

import com.fms.hr_crm.platform.mapper.TenantMapper;
import com.fms.hr_crm.platform.model.dto.CreateTenantRequest;
import com.fms.hr_crm.platform.model.entity.Tenant;
import com.fms.hr_crm.platform.model.entity.TenantPlan;
import com.fms.hr_crm.platform.repository.TenantRepository;
import com.fms.hr_crm.platform.util.TenantHelper;
import com.fms.hr_crm.platform.validator.TenantValidator;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class TenantServiceCreateTest {

    private final TenantRepository repo = mock(TenantRepository.class);
    private final TenantMapper mapper = mock(TenantMapper.class);
    private final AuthProvisionService auth = mock(AuthProvisionService.class);
    private final TenantUserProvisionService profiles = mock(TenantUserProvisionService.class);
    private final TenantSchemaService schemas = mock(TenantSchemaService.class);
    private final TenantService service = new TenantService(repo, mock(TenantHelper.class), mock(TenantValidator.class),
            mapper, auth, profiles, schemas, mock(ApplicationEventPublisher.class));

    @Test
    void createTenantProvisionsLoginAndTenantProfileForFirstAdmin() {
        var request = new CreateTenantRequest("Acme", TenantPlan.STARTER, "admin@acme.local", "Asha", "A", "Password1!");
        var tenant = new Tenant();
        tenant.setId(UUID.randomUUID());
        tenant.setName("Acme");
        tenant.setPlan(TenantPlan.STARTER);
        var adminId = UUID.randomUUID();
        when(mapper.toTenant(request)).thenReturn(tenant);
        when(repo.save(any(Tenant.class))).thenReturn(tenant);
        when(auth.createFirstAdmin(tenant.getId(), request)).thenReturn(adminId);

        service.createTenant(request, "owner@x.local");

        verify(profiles).provisionAdminProfile(tenant.getId(), adminId, "admin@acme.local", "Asha", "A");
        verify(schemas).createSchema(tenant.getId());
    }
}
