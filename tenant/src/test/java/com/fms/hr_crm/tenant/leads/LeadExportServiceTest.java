package com.fms.hr_crm.tenant.leads;

import com.fms.hr_crm.tenant.export.Csv;

import com.fms.hr_crm.tenant.model.enums.DataScope;
import com.fms.hr_crm.tenant.repository.LeadRepository;
import com.fms.hr_crm.tenant.repository.TenantUserRepository;
import com.fms.hr_crm.tenant.security.RecordAccess;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import static com.fms.hr_crm.tenant.leads.LeadToolsFixtures.TENANT;
import static com.fms.hr_crm.tenant.leads.LeadToolsFixtures.lead;
import static com.fms.hr_crm.tenant.leads.LeadToolsFixtures.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class LeadExportServiceTest {

    private final LeadRepository leads = mock(LeadRepository.class);
    private final LeadExportService service = new LeadExportService(leads, new RecordAccess(mock(TenantUserRepository.class)));

    @Test
    void exportsVisibleLeadsOldestFirstWithAHeaderAndBom() {
        var admin = user(DataScope.ALL);
        when(leads.findAllByTenantId(TENANT)).thenReturn(List.of(
                lead("New", null, null, null, 1), lead("=Old", "o@x.com", "99", null, 5)));
        var text = new String(service.exportCsv(admin), StandardCharsets.UTF_8);
        var rows = Csv.parse(text);
        assertThat(text).startsWith("\uFEFF");
        assertThat(rows.get(0)).isEqualTo(LeadExportService.HEADER);
        assertThat(rows.get(1).get(0)).isEqualTo("'=Old");
        assertThat(rows.get(2).get(0)).isEqualTo("New");
    }

    @Test
    void agentsExportOnlyTheirOwnLeads() {
        var agent = user(DataScope.OWN);
        when(leads.findAllByTenantIdAndAssignedAgentIdIn(TENANT, Set.of(agent.getUserId())))
                .thenReturn(List.of(lead("Mine", null, null, agent.getUserId(), 1)));
        var rows = Csv.parse(new String(service.exportCsv(agent), StandardCharsets.UTF_8));
        assertThat(rows).hasSize(2);
        verify(leads, never()).findAllByTenantId(TENANT);
    }
}
