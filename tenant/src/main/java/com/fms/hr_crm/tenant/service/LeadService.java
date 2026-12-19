package com.fms.hr_crm.tenant.service;

import com.fms.hr_crm.tenant.exception.ResourceNotFoundException;
import com.fms.hr_crm.tenant.model.dto.request.CreateLeadRequest;
import com.fms.hr_crm.tenant.model.dto.request.UpdateLeadRequest;
import com.fms.hr_crm.tenant.model.dto.response.LeadResponse;
import com.fms.hr_crm.tenant.model.entity.Lead;
import com.fms.hr_crm.tenant.model.enums.LeadStatus;
import com.fms.hr_crm.tenant.repository.LeadRepository;
import com.fms.hr_crm.tenant.security.RecordAccess;
import com.fms.hr_crm.tenant.security.TenantUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class LeadService {

    private final LeadRepository leadRepository;
    private final RecordAccess recordAccess;
    private final com.fms.hr_crm.tenant.notify.TenantNotifier notifier;
    private final com.fms.hr_crm.tenant.leads.LeadAssignees assignees;

    /** The leads the user may see: all, their team's or their own (record-level rule). */
    public List<LeadResponse> listVisibleLeads(TenantUser user) {
        var leads = recordAccess.visibleAssignees(user)
                .map(ids -> leadRepository.findAllByTenantIdAndAssignedAgentIdIn(user.getTenantId(), ids))
                .orElseGet(() -> leadRepository.findAllByTenantId(user.getTenantId()));
        return leads.stream().map(LeadResponse::from).toList();
    }

    /** One lead, if the user may see it; otherwise 404, so other people's leads stay invisible. */
    public LeadResponse getVisibleLead(TenantUser user, UUID leadId) {
        return LeadResponse.from(findVisibleOrThrow(user, leadId));
    }

    /** Updates a lead the user may see. */
    @Transactional
    public LeadResponse updateVisibleLead(TenantUser user, UUID leadId, UpdateLeadRequest request) {
        findVisibleOrThrow(user, leadId);
        return updateLead(user.getTenantId(), leadId, request);
    }



    public LeadResponse getLead(UUID tenantId, UUID leadId) {
        return LeadResponse.from(findOrThrow(tenantId, leadId));
    }

    @Transactional
    public LeadResponse createLead(UUID tenantId, UUID agentId, CreateLeadRequest request) {
        log.info("Creating lead for tenant {}, agent {}", tenantId, agentId);
        var lead = Lead.builder()
                .tenantId(tenantId)
                .firstName(request.firstName())
                .lastName(request.lastName())
                .email(request.email())
                .phone(request.phone())
                .source(request.source())
                .status(request.status() != null ? request.status() : LeadStatus.NEW)
                .assignedAgentId(agentId)
                .notes(request.notes())
                .build();
        return LeadResponse.from(leadRepository.save(lead));
    }

    @Transactional
    public LeadResponse updateLead(UUID tenantId, UUID leadId, UpdateLeadRequest request) {
        log.info("Updating lead {} for tenant {}", leadId, tenantId);
        var lead = findOrThrow(tenantId, leadId);
        if (request.firstName() != null) lead.setFirstName(request.firstName());
        if (request.lastName() != null) lead.setLastName(request.lastName());
        if (request.email() != null) lead.setEmail(request.email());
        if (request.phone() != null) lead.setPhone(request.phone());
        if (request.source() != null) lead.setSource(request.source());
        if (request.status() != null) lead.setStatus(request.status());
        if (request.notes() != null) lead.setNotes(request.notes());
        if (request.doNotCall() != null && request.doNotCall() != lead.isDoNotCall()) {
            lead.setDoNotCall(request.doNotCall());
            log.info("Lead {} do-not-call set to {}", leadId, request.doNotCall());
        }
        return LeadResponse.from(leadRepository.save(lead));
    }

    @Transactional
    public LeadResponse assignLead(UUID tenantId, UUID leadId, UUID agentId) {
        log.info("Assigning lead {} to agent {} for tenant {}", leadId, agentId, tenantId);
        var lead = findOrThrow(tenantId, leadId);
        var previous = lead.getAssignedAgentId();
        lead.setAssignedAgentId(agentId);
        var saved = leadRepository.save(lead);
        if (agentId != null && !agentId.equals(previous)) {
            var name = (saved.getFirstName() + " " + (saved.getLastName() == null ? "" : saved.getLastName())).strip();
            notifier.notify(tenantId, agentId, "LEAD_ASSIGNED", "New lead: " + name,
                    "The lead " + name + " is now assigned to you.", "/tenant/leads");
        }
        return LeadResponse.from(saved);
    }

    /**
     * Gives many leads to one colleague at once; leads the person cannot see are left out. The colleague gets one
     * notification. Returns how many leads changed hands.
     */
    @Transactional
    public int bulkAssign(TenantUser user, java.util.Collection<UUID> leadIds, UUID agentId) {
        if (leadIds == null || leadIds.isEmpty() || leadIds.size() > 1000) {
            throw new IllegalArgumentException("Choose between 1 and 1000 leads");
        }
        assignees.requireActive(user.getTenantId(), agentId);
        int changed = 0;
        for (var id : new java.util.LinkedHashSet<>(leadIds)) {
            var lead = leadRepository.findByIdAndTenantId(id, user.getTenantId()).orElse(null);
            if (lead == null || !recordAccess.canSee(user, lead.getAssignedAgentId()) || agentId.equals(lead.getAssignedAgentId())) {
                continue;
            }
            lead.setAssignedAgentId(agentId);
            changed++;
        }
        if (changed > 0) {
            notifier.notify(user.getTenantId(), agentId, "LEAD_ASSIGNED",
                    changed == 1 ? "A lead was assigned to you" : changed + " leads were assigned to you",
                    "Open your leads to follow them up.", "/tenant/leads");
        }
        log.info("{} leads assigned to {} in tenant {}", changed, agentId, user.getTenantId());
        return changed;
    }

    @Transactional
    public void deleteLead(UUID tenantId, UUID leadId) {
        log.info("Deleting lead {} for tenant {}", leadId, tenantId);
        var lead = findOrThrow(tenantId, leadId);
        leadRepository.delete(lead);
    }

    private Lead findVisibleOrThrow(TenantUser user, UUID leadId) {
        var lead = findOrThrow(user.getTenantId(), leadId);
        if (!recordAccess.canSee(user, lead.getAssignedAgentId())) {
            throw new ResourceNotFoundException("Lead", leadId);
        }
        return lead;
    }

    private Lead findOrThrow(UUID tenantId, UUID leadId) {
        return leadRepository.findByIdAndTenantId(leadId, tenantId)
                .orElseThrow(() -> new ResourceNotFoundException("Lead", leadId));
    }
}
