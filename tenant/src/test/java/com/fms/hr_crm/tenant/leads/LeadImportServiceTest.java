package com.fms.hr_crm.tenant.leads;

import com.fms.hr_crm.common.security.Permission;
import com.fms.hr_crm.tenant.account.TenantAuditRecorder;
import com.fms.hr_crm.tenant.leads.LeadImportService.Duplicates;
import com.fms.hr_crm.tenant.model.entity.Lead;
import com.fms.hr_crm.tenant.model.enums.DataScope;
import com.fms.hr_crm.tenant.model.enums.LeadStatus;
import com.fms.hr_crm.tenant.repository.LeadRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static com.fms.hr_crm.tenant.leads.LeadToolsFixtures.TENANT;
import static com.fms.hr_crm.tenant.leads.LeadToolsFixtures.lead;
import static com.fms.hr_crm.tenant.leads.LeadToolsFixtures.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class LeadImportServiceTest {

    private final LeadRepository leads = mock(LeadRepository.class);
    private final LeadAssignees assignees = mock(LeadAssignees.class);
    private final TenantAuditRecorder audit = mock(TenantAuditRecorder.class);
    private final LeadImportService service = new LeadImportService(leads, assignees, audit);
    private final String header = "First Name,last_name,E-mail,Mobile,Status,Notes\n";

    private static byte[] csv(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    @SuppressWarnings("unchecked")
    private List<Lead> saved() {
        ArgumentCaptor<List<Lead>> captor = ArgumentCaptor.forClass(List.class);
        verify(leads).saveAll(captor.capture());
        return captor.getValue();
    }

    @Test
    void importsGoodRowsAndReportsBadOnes() {
        var me = user(DataScope.ALL);
        when(assignees.isActive(TENANT, me.getUserId())).thenReturn(true);
        var report = service.importCsv(me, csv(header
                + "Asha,K,asha@x.com,98765 43210,qualified,warm\n"
                + ",NoFirst,,,,\n"
                + "Ravi,,not-an-email,,,\n"
                + "Meera,,,,LOST,\n"
                + "Dev,,dev@x.com,,closed won,\n"), false, Duplicates.SKIP, null);

        assertThat(report.rows()).isEqualTo(5);
        assertThat(report.created()).isEqualTo(2);
        assertThat(report.failed()).isEqualTo(3);
        assertThat(report.problems()).extracting(LeadImportService.RowProblem::line).containsExactly(3, 4, 5);
        var saved = saved();
        assertThat(saved.get(0).getStatus()).isEqualTo(LeadStatus.QUALIFIED);
        assertThat(saved.get(0).getSource()).isEqualTo("Import");
        assertThat(saved.get(0).getAssignedAgentId()).isEqualTo(me.getUserId());
        assertThat(saved.get(1).getStatus()).isEqualTo(LeadStatus.CLOSED_WON);
        verify(audit).record(eq(TENANT), eq("LEADS_IMPORTED"), anyString());
    }

    @Test
    void duplicatesAreSkippedOrCreatedAsAsked() {
        var me = user(DataScope.ALL);
        when(leads.findAllByTenantId(TENANT)).thenReturn(List.of(lead("Old", "ASHA@x.com", null, null, 3)));
        var file = csv(header + "Asha,,asha@x.com,,,\nAsha2,,,+91 98765 43210,,\nAsha3,,,9876543210,,\n");

        var skipped = service.importCsv(me, file, false, Duplicates.SKIP, null);
        assertThat(skipped.created()).isEqualTo(1);
        assertThat(skipped.duplicates()).isEqualTo(2);
        assertThat(skipped.failed()).isZero();

        var created = service.importCsv(me, file, true, Duplicates.CREATE, null);
        assertThat(created.created()).isEqualTo(3);
        assertThat(created.preview()).isTrue();
        verify(leads, times(1)).saveAll(anyList()); // the preview saved nothing
    }

    @Test
    void givingImportedLeadsToSomeoneElseNeedsTheAssignPermission() {
        var other = UUID.randomUUID();
        assertThatThrownBy(() -> service.importCsv(user(DataScope.OWN), csv(header + "A,,,,,\n"), false, Duplicates.SKIP, other))
                .isInstanceOf(AccessDeniedException.class);

        var manager = user(DataScope.ALL, Permission.LEADS_ASSIGN);
        service.importCsv(manager, csv(header + "A,,,,,\n"), false, Duplicates.SKIP, other);
        verify(assignees).requireActive(TENANT, other);
        assertThat(saved().get(0).getAssignedAgentId()).isEqualTo(other);
    }

    @Test
    void badFilesAreRefused() {
        var me = user(DataScope.ALL);
        assertThatThrownBy(() -> service.importCsv(me, new byte[0], false, Duplicates.SKIP, null))
                .hasMessageContaining("empty");
        assertThatThrownBy(() -> service.importCsv(me, new byte[LeadImportService.MAX_BYTES + 1], false, Duplicates.SKIP, null))
                .hasMessageContaining("2 MB");
        assertThatThrownBy(() -> service.importCsv(me, csv("\n\n"), false, Duplicates.SKIP, null))
                .hasMessageContaining("header");
        assertThatThrownBy(() -> service.importCsv(me, csv("Email\nx@y.z\n"), false, Duplicates.SKIP, null))
                .hasMessageContaining("First name");
        assertThatThrownBy(() -> service.importCsv(me, csv("Name\n" + "a\n".repeat(LeadImportService.MAX_ROWS + 1)),
                false, Duplicates.SKIP, null)).hasMessageContaining("At most");
        verify(leads, never()).saveAll(any());
    }

    @Test
    void anImporterWithoutAProfileLeavesLeadsUnassigned() {
        service.importCsv(user(DataScope.ALL), csv("name\nA\n"), false, Duplicates.SKIP, null);
        assertThat(saved().get(0).getAssignedAgentId()).isNull();
    }
}
