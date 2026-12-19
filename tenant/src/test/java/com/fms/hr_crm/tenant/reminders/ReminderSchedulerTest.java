package com.fms.hr_crm.tenant.reminders;

import com.fms.hr_crm.common.api.platform.TenantDirectoryApi;
import com.fms.hr_crm.common.tenant.TenantExecutor;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class ReminderSchedulerTest {

    @Test
    void everyActiveOrganisationIsCheckedAndOneFailureDoesNotStopTheRest() {
        var tenants = mock(TenantDirectoryApi.class);
        var reminders = mock(ReminderService.class);
        var broken = UUID.randomUUID();
        var fine = UUID.randomUUID();
        when(tenants.listActiveTenantIds()).thenReturn(List.of(broken, fine));
        when(reminders.sendDue(broken)).thenThrow(new IllegalStateException("schema missing"));
        when(reminders.sendDue(fine)).thenReturn(new ReminderService.Sent(1, 2));

        var scheduler = new ReminderScheduler(tenants, new TenantExecutor(), reminders);
        assertThat(scheduler.run()).isEqualTo(3);
        scheduler.tick();
        verify(reminders, times(2)).sendDue(fine);
    }
}
