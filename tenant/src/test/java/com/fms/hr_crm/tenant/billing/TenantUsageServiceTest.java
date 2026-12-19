package com.fms.hr_crm.tenant.billing;

import com.fms.hr_crm.tenant.model.enums.UserStatus;
import com.fms.hr_crm.tenant.repository.TeamRepository;
import com.fms.hr_crm.tenant.repository.TenantUserRepository;
import com.fms.hr_crm.tenant.service.LicenseGuard;
import com.fms.hr_crm.tenant.voice.repository.VoiceCallRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TenantUsageServiceTest {

    @Test
    void countsPeopleTeamsAndThisMonthsCalls() {
        var users = mock(TenantUserRepository.class);
        var teams = mock(TeamRepository.class);
        var calls = mock(VoiceCallRepository.class);
        var documents = mock(com.fms.hr_crm.tenant.documents.DocumentRepository.class);
        var service = new TenantUsageService(users, teams, calls,
                Clock.fixed(Instant.parse("2027-03-10T12:00:00Z"), ZoneOffset.UTC), documents);
        var tenant = UUID.randomUUID();
        var since = Instant.parse("2027-03-01T00:00:00Z");
        when(users.countByTenantIdAndStatusNot(tenant, UserStatus.DELETED)).thenReturn(6L);
        when(users.countByTenantIdAndRoleInAndStatusNot(tenant, LicenseGuard.RECRUITER_SEATS, UserStatus.DELETED)).thenReturn(3L);
        when(teams.countByTenantId(tenant)).thenReturn(2L);
        when(calls.sumDurationSecSince(tenant, since)).thenReturn(125L);
        when(calls.countByTenantIdAndQueuedAtGreaterThanEqual(tenant, since)).thenReturn(4L);
        when(documents.sumSizeBytes(tenant)).thenReturn(1024L * 1024L + 1);
        var usage = service.usage(tenant);
        assertThat(usage.storageMb()).isEqualTo(2);
        assertThat(service.monthStart()).isEqualTo(since);
        assertThat(usage.users()).isEqualTo(6);
        assertThat(usage.recruiters()).isEqualTo(3);
        assertThat(usage.teams()).isEqualTo(2);
        assertThat(usage.aiMinutesThisMonth()).isEqualTo(3);
        assertThat(usage.aiCallsThisMonth()).isEqualTo(4);
    }
}
