package com.fms.hr_crm.tenant.mapper;

import com.fms.hr_crm.common.model.UserType;
import com.fms.hr_crm.common.util.UUIDUtil;
import com.fms.hr_crm.tenant.model.dto.request.CreateUserRequest;
import com.fms.hr_crm.tenant.security.TenantUser;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class TenantUserMapper {
    public TenantUser toTenantUser(UUID tenantId, CreateUserRequest request) {
        return new TenantUser(
                UUIDUtil.random(),
                request.email(),
                request.role().name(),
                tenantId ,
                UserType.TENANT.name()


        );
    }
}
