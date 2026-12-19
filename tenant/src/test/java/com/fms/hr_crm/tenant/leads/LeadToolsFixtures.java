package com.fms.hr_crm.tenant.leads;

import com.fms.hr_crm.common.security.Permission;
import com.fms.hr_crm.tenant.model.entity.Lead;
import com.fms.hr_crm.tenant.model.enums.DataScope;
import com.fms.hr_crm.tenant.model.enums.LeadStatus;
import com.fms.hr_crm.tenant.security.TenantAccess;
import com.fms.hr_crm.tenant.security.TenantUser;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.UUID;

final class LeadToolsFixtures {

    static final UUID TENANT = UUID.randomUUID();

    private LeadToolsFixtures() {
    }

    static TenantUser user(DataScope scope, Permission... permissions) {
        var set = EnumSet.noneOf(Permission.class);
        set.addAll(java.util.List.of(permissions));
        return new TenantUser(UUID.randomUUID(), "u@x.local", "SALES_MANAGER", TENANT, "TENANT",
                new TenantAccess(set, scope, null, null));
    }

    static Lead lead(String first, String email, String phone, UUID assignee, int daysAgo) {
        var lead = Lead.builder().tenantId(TENANT).firstName(first).email(email).phone(phone)
                .assignedAgentId(assignee).status(LeadStatus.NEW).build();
        lead.setId(UUID.randomUUID());
        lead.setCreatedAt(LocalDateTime.now().minusDays(daysAgo));
        return lead;
    }
}
