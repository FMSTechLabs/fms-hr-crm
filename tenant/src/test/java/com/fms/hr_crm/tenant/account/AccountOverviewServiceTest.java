package com.fms.hr_crm.tenant.account;

import com.fms.hr_crm.common.api.platform.TenantAccountApi;
import com.fms.hr_crm.tenant.model.enums.UserStatus;
import com.fms.hr_crm.tenant.repository.ClientRepository;
import com.fms.hr_crm.tenant.repository.LeadRepository;
import com.fms.hr_crm.tenant.repository.PropertyRepository;
import com.fms.hr_crm.tenant.repository.TenantUserRepository;
import com.fms.hr_crm.tenant.service.LicenseGuard;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class AccountOverviewServiceTest {

    private final TenantAccountApi api = mock(TenantAccountApi.class);
    private final TenantUserRepository users = mock(TenantUserRepository.class);
    private final LeadRepository leads = mock(LeadRepository.class);
    private final ClientRepository clients = mock(ClientRepository.class);
    private final PropertyRepository properties = mock(PropertyRepository.class);
    private final VoiceCallRepository calls = mock(VoiceCallRepository.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-19T10:00:00Z"), ZoneOffset.UTC);
    private final AccountOverviewService service =
            new AccountOverviewService(api, users, leads, clients, properties, calls, clock);

    @Test
    void countsUsageFromTheAgencysDataAgainstThePlan() {
        var tenant = UUID.randomUUID();
        when(api.subscription(tenant)).thenReturn(new TenantAccountApi.Subscription("STARTER", "Starter", null, "INR",
                "TRIAL", null, 3, 2, 2048L, null));
        when(users.countByTenantIdAndStatus(tenant, UserStatus.ACTIVE)).thenReturn(4L);
        when(users.countByTenantIdAndStatus(tenant, UserStatus.INVITED)).thenReturn(1L);
        when(users.countByTenantIdAndRoleInAndStatusNot(tenant, LicenseGuard.RECRUITER_SEATS, UserStatus.DELETED)).thenReturn(2L);
        when(users.countByTenantIdAndRoleInAndStatusNot(tenant, LicenseGuard.VIEWER_SEATS, UserStatus.DELETED)).thenReturn(1L);
        when(leads.countByTenantId(tenant)).thenReturn(12L);
        when(clients.countByTenantId(tenant)).thenReturn(5L);
        when(properties.countByTenantId(tenant)).thenReturn(7L);
        when(calls.sumDurationSecSince(tenant, Instant.parse("2026-12-01T00:00:00Z"))).thenReturn(61L);

        var overview = service.overview(tenant);

        assertThat(overview.activeUsers()).isEqualTo(4);
        assertThat(overview.pendingInvitations()).isEqualTo(1);
        assertThat(overview.teamSeatsUsed()).isEqualTo(2);
        assertThat(overview.teamSeatsLimit()).isEqualTo(3);
        assertThat(overview.viewerSeatsUsed()).isEqualTo(1);
        assertThat(overview.viewerSeatsLimit()).isEqualTo(2);
        assertThat(overview.leads()).isEqualTo(12);
        assertThat(overview.clients()).isEqualTo(5);
        assertThat(overview.properties()).isEqualTo(7);
        assertThat(overview.aiCallMinutesThisMonth()).isEqualTo(2);   // 61 seconds, rounded up
        assertThat(overview.storageUsedMb()).isNull();
        assertThat(overview.storageLimitMb()).isEqualTo(2048L);
    }
}
