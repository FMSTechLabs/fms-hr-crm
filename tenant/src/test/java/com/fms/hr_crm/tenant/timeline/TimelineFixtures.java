package com.fms.hr_crm.tenant.timeline;

import com.fms.hr_crm.common.security.Permission;
import com.fms.hr_crm.tenant.model.enums.DataScope;
import com.fms.hr_crm.tenant.security.TenantAccess;
import com.fms.hr_crm.tenant.security.TenantUser;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

final class TimelineFixtures {

    static final UUID TENANT = UUID.randomUUID();

    private TimelineFixtures() {
    }

    static TenantUser user(DataScope scope, Permission... permissions) {
        var set = EnumSet.noneOf(Permission.class);
        set.addAll(List.of(permissions));
        return new TenantUser(UUID.randomUUID(), "u@x.local", "SALES_AGENT", TENANT, "TENANT",
                new TenantAccess(set, scope, null, null));
    }
}
