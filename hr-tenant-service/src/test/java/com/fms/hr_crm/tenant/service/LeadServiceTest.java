package com.fms.hr_crm.tenant.service;

import com.fms.hr_crm.tenant.model.dto.request.CreateLeadRequest;
import com.fms.hr_crm.tenant.model.entity.Lead;
import com.fms.hr_crm.tenant.model.enums.LeadStatus;
import com.fms.hr_crm.tenant.repository.LeadRepository;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class LeadServiceTest {

    private final LeadRepository leadRepository = mock(LeadRepository.class);
    private final LeadService leadService = new LeadService(leadRepository);

    @Test
    void createLeadWithoutStatusDefaultsToNew() {
        when(leadRepository.save(any(Lead.class))).thenAnswer(inv -> inv.getArgument(0));
        var response = leadService.createLead(UUID.randomUUID(), UUID.randomUUID(),
                new CreateLeadRequest("Asha", "K", null, "999", "Website", null, null));
        assertThat(response.status()).isEqualTo(LeadStatus.NEW);
    }

    @Test
    void createLeadKeepsGivenStatusAndAssignsCreator() {
        var agent = UUID.randomUUID();
        when(leadRepository.save(any(Lead.class))).thenAnswer(inv -> inv.getArgument(0));
        var response = leadService.createLead(UUID.randomUUID(), agent,
                new CreateLeadRequest("Asha", null, null, null, null, LeadStatus.QUALIFIED, null));
        assertThat(response.status()).isEqualTo(LeadStatus.QUALIFIED);
        assertThat(response.assignedAgentId()).isEqualTo(agent);
    }
}
