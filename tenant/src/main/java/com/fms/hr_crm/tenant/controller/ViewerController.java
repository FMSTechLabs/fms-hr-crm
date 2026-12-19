package com.fms.hr_crm.tenant.controller;

import com.fms.hr_crm.tenant.model.dto.response.*;
import com.fms.hr_crm.tenant.security.TenantUser;
import com.fms.hr_crm.tenant.service.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * Read-only endpoints for viewers. No create/update/delete operations.
 */
@RestController
@RequestMapping("/api/tenant/viewer")
@RequiredArgsConstructor
public class ViewerController {

    private final LeadService leadService;
    private final com.fms.hr_crm.tenant.timeline.RecordVisibility visibility;
    private final ClientService clientService;
    private final PropertyService propertyService;
    private final AppointmentService appointmentService;
    private final DealService dealService;
    private final DashboardService dashboardService;
    private final CompanySettingsService companySettingsService;

    @GetMapping("/dashboard")
    public DashboardResponse getDashboard(@AuthenticationPrincipal TenantUser currentTenantUser) {
        return dashboardService.getDashboard(currentTenantUser.getTenantId());
    }

    @GetMapping("/leads")
    public List<LeadResponse> listLeads(@AuthenticationPrincipal TenantUser currentTenantUser) {
        return leadService.listVisibleLeads(currentTenantUser);
    }

    @GetMapping("/leads/{leadId}")
    public LeadResponse getLead(@AuthenticationPrincipal TenantUser currentTenantUser,
                                @PathVariable UUID leadId) {
        return leadService.getVisibleLead(currentTenantUser, leadId);
    }

    @GetMapping("/clients")
    public List<ClientResponse> listClients(@AuthenticationPrincipal TenantUser currentTenantUser) {
        return clientService.listClients(currentTenantUser.getTenantId());
    }

    @GetMapping("/clients/{clientId}")
    public ClientResponse getClient(@AuthenticationPrincipal TenantUser currentTenantUser,
                                    @PathVariable UUID clientId) {
        visibility.require(currentTenantUser, com.fms.hr_crm.tenant.timeline.RecordType.CLIENT, clientId);
        return clientService.getClient(currentTenantUser.getTenantId(), clientId);
    }

    @GetMapping("/properties")
    public List<PropertyResponse> listProperties(@AuthenticationPrincipal TenantUser currentTenantUser) {
        return propertyService.listProperties(currentTenantUser.getTenantId());
    }

    @GetMapping("/properties/{propertyId}")
    public PropertyResponse getProperty(@AuthenticationPrincipal TenantUser currentTenantUser,
                                        @PathVariable UUID propertyId) {
        visibility.require(currentTenantUser, com.fms.hr_crm.tenant.timeline.RecordType.PROPERTY, propertyId);
        return propertyService.getProperty(currentTenantUser.getTenantId(), propertyId);
    }

    @GetMapping("/appointments")
    public List<AppointmentResponse> listAppointments(@AuthenticationPrincipal TenantUser currentTenantUser) {
        return appointmentService.listAppointments(currentTenantUser.getTenantId());
    }

    @GetMapping("/deals")
    public List<DealResponse> listDeals(@AuthenticationPrincipal TenantUser currentTenantUser) {
        return dealService.listDeals(currentTenantUser.getTenantId());
    }

    @GetMapping("/deals/{dealId}")
    public DealResponse getDeal(@AuthenticationPrincipal TenantUser currentTenantUser,
                                @PathVariable UUID dealId) {
        return dealService.getDeal(currentTenantUser.getTenantId(), dealId);
    }

    @GetMapping("/settings")
    public CompanySettingsResponse getSettings(@AuthenticationPrincipal TenantUser currentTenantUser) {
        return companySettingsService.getSettings(currentTenantUser.getTenantId());
    }

    @GetMapping("/settings/offices")
    public List<OfficeLocationResponse> listOffices(@AuthenticationPrincipal TenantUser currentTenantUser) {
        return companySettingsService.listOffices(currentTenantUser.getTenantId());
    }
}
