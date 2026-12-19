package com.fms.hr_crm.tenant.leads;

import com.fms.hr_crm.tenant.model.entity.TenantUser;
import com.fms.hr_crm.tenant.model.enums.UserStatus;
import com.fms.hr_crm.tenant.repository.TenantUserRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class LeadAssigneesTest {

    private final TenantUserRepository users = mock(TenantUserRepository.class);
    private final LeadAssignees assignees = new LeadAssignees(users);
    private final UUID tenant = UUID.randomUUID();

    private UUID person(UserStatus status) {
        var id = UUID.randomUUID();
        var user = new TenantUser();
        user.setStatus(status);
        when(users.findByAuthUserIdAndTenantId(id, tenant)).thenReturn(Optional.of(user));
        return id;
    }

    @Test
    void onlyColleaguesWhoStillWorkHereCanTakeLeads() {
        assertThat(assignees.isActive(tenant, person(UserStatus.ACTIVE))).isTrue();
        assertThat(assignees.isActive(tenant, person(UserStatus.INVITED))).isTrue();
        assertThat(assignees.isActive(tenant, person(UserStatus.DEACTIVATED))).isFalse();
        assertThat(assignees.isActive(tenant, person(UserStatus.DELETED))).isFalse();
        assertThat(assignees.isActive(tenant, UUID.randomUUID())).isFalse();
        assertThat(assignees.isActive(tenant, null)).isFalse();
        assertThatThrownBy(() -> assignees.requireActive(tenant, person(UserStatus.DELETED)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
