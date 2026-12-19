package com.fms.hr_crm.tenant.timeline;

import com.fms.hr_crm.common.security.Permission;
import com.fms.hr_crm.tenant.exception.ResourceNotFoundException;
import com.fms.hr_crm.tenant.model.entity.Client;
import com.fms.hr_crm.tenant.model.entity.Lead;
import com.fms.hr_crm.tenant.model.entity.Property;
import com.fms.hr_crm.tenant.model.enums.DataScope;
import com.fms.hr_crm.tenant.repository.ClientRepository;
import com.fms.hr_crm.tenant.repository.LeadRepository;
import com.fms.hr_crm.tenant.repository.PropertyRepository;
import com.fms.hr_crm.tenant.repository.TenantUserRepository;
import com.fms.hr_crm.tenant.security.RecordAccess;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;
import java.util.UUID;

import static com.fms.hr_crm.tenant.timeline.TimelineFixtures.TENANT;
import static com.fms.hr_crm.tenant.timeline.TimelineFixtures.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class RecordVisibilityTest {

    private final LeadRepository leads = mock(LeadRepository.class);
    private final ClientRepository clients = mock(ClientRepository.class);
    private final PropertyRepository properties = mock(PropertyRepository.class);
    private final RecordVisibility visibility = new RecordVisibility(leads, clients, properties,
            new RecordAccess(mock(TenantUserRepository.class)));

    @Test
    void ownScopeSeesOnlyOwnRecordsOfEachType() {
        var agent = user(DataScope.OWN, Permission.LEADS_VIEW, Permission.CLIENTS_VIEW, Permission.PROPERTIES_VIEW);
        var lead = Lead.builder().firstName("Asha").lastName("K").assignedAgentId(agent.getUserId()).build();
        var client = Client.builder().firstName("Ravi").assignedAgentId(UUID.randomUUID()).build();
        var property = Property.builder().title("Flat 4B").assignedAgentId(agent.getUserId()).build();
        var leadId = UUID.randomUUID();
        var clientId = UUID.randomUUID();
        var propertyId = UUID.randomUUID();
        when(leads.findByIdAndTenantId(leadId, TENANT)).thenReturn(Optional.of(lead));
        when(clients.findByIdAndTenantId(clientId, TENANT)).thenReturn(Optional.of(client));
        when(properties.findByIdAndTenantId(propertyId, TENANT)).thenReturn(Optional.of(property));

        assertThat(visibility.require(agent, RecordType.LEAD, leadId).title()).isEqualTo("Asha K");
        assertThat(visibility.require(agent, RecordType.PROPERTY, propertyId).title()).isEqualTo("Flat 4B");
        assertThatThrownBy(() -> visibility.require(agent, RecordType.CLIENT, clientId))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> visibility.require(agent, RecordType.LEAD, UUID.randomUUID()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void theRecordTypesViewPermissionIsNeeded() {
        var finance = user(DataScope.ALL, Permission.DEALS_VIEW);
        assertThatThrownBy(() -> visibility.require(finance, RecordType.LEAD, UUID.randomUUID()))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(leads);
    }

    @Test
    void recordTypesParseLooselyAndRejectOthers() {
        assertThat(RecordType.parse(" client ")).isEqualTo(RecordType.CLIENT);
        assertThat(RecordType.LEAD.change()).isEqualTo(Permission.LEADS_UPDATE);
        assertThatThrownBy(() -> RecordType.parse("DEAL")).isInstanceOf(IllegalArgumentException.class);
    }
}
