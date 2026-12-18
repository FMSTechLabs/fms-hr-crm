package com.fms.hr_crm.tenant.controller;

import com.fms.hr_crm.tenant.model.dto.request.*;
import com.fms.hr_crm.tenant.model.dto.response.*;
import com.fms.hr_crm.tenant.security.TenantUser;
import com.fms.hr_crm.tenant.service.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * Admin-only endpoints for user management, team management, company settings, lead assignment,
 * and tenant-wide lists of every record.
 */
@RestController
@RequestMapping("/api/tenant/admin")
@RequiredArgsConstructor
public class AdminController {

    private final UserManagementService userManagementService;
    private final TeamService teamService;
    private final LeadService leadService;
    private final CompanySettingsService companySettingsService;
    private final DashboardService dashboardService;
    private final ClientService clientService;
    private final PropertyService propertyService;
    private final AppointmentService appointmentService;
    private final DealService dealService;
    private final TaskService taskService;

    // ── Dashboard ──────────────────────────────────────────────────────────────

    @GetMapping("/dashboard")
    public DashboardResponse getDashboard(@AuthenticationPrincipal TenantUser currentTenantUser) {
        return dashboardService.getDashboard(currentTenantUser.getTenantId());
    }

    // ── Users ──────────────────────────────────────────────────────────────────

    @GetMapping("/users")
    public List<UserResponse> listUsers(@AuthenticationPrincipal TenantUser currentTenantUser) {
        return userManagementService.listUsers(currentTenantUser.getTenantId());
    }

    @GetMapping("/users/{userId}")
    public UserResponse getUser(@AuthenticationPrincipal TenantUser currentTenantUser,
                                @PathVariable UUID userId) {
        return userManagementService.getUser(currentTenantUser.getTenantId(), userId);
    }

    @PostMapping("/users")
    public ResponseEntity<UserResponse> createUser(@AuthenticationPrincipal TenantUser currentTenantUser,
                                                   @Valid @RequestBody CreateUserRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(userManagementService.createUser(currentTenantUser.getTenantId(), request));
    }

    @PutMapping("/users/{userId}")
    public UserResponse updateUser(@AuthenticationPrincipal TenantUser currentTenantUser,
                                   @PathVariable UUID userId,
                                   @RequestBody UpdateUserRequest request) {
        return userManagementService.updateUser(currentTenantUser.getTenantId(), userId, request);
    }

    @DeleteMapping("/users/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteUser(@AuthenticationPrincipal TenantUser currentTenantUser,
                           @PathVariable UUID userId) {
        userManagementService.deleteUser(currentTenantUser.getTenantId(), userId);
    }

    @PostMapping("/users/{userId}/invitation/resend")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resendInvitation(@AuthenticationPrincipal TenantUser currentTenantUser,
                                 @PathVariable UUID userId) {
        userManagementService.resendInvitation(currentTenantUser.getTenantId(), userId);
    }

    @DeleteMapping("/users/{userId}/invitation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeInvitation(@AuthenticationPrincipal TenantUser currentTenantUser,
                                 @PathVariable UUID userId) {
        userManagementService.revokeInvitation(currentTenantUser.getTenantId(), userId);
    }

    // ── Teams ──────────────────────────────────────────────────────────────────

    @GetMapping("/teams")
    public List<TeamResponse> listTeams(@AuthenticationPrincipal TenantUser currentTenantUser) {
        return teamService.listTeams(currentTenantUser.getTenantId());
    }

    @PostMapping("/teams")
    public ResponseEntity<TeamResponse> createTeam(@AuthenticationPrincipal TenantUser currentTenantUser,
                                                   @Valid @RequestBody CreateTeamRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(teamService.createTeam(currentTenantUser.getTenantId(), request));
    }

    @PutMapping("/teams/{teamId}")
    public TeamResponse updateTeam(@AuthenticationPrincipal TenantUser currentTenantUser,
                                   @PathVariable UUID teamId,
                                   @RequestBody CreateTeamRequest request) {
        return teamService.updateTeam(currentTenantUser.getTenantId(), teamId, request);
    }

    @DeleteMapping("/teams/{teamId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteTeam(@AuthenticationPrincipal TenantUser currentTenantUser,
                           @PathVariable UUID teamId) {
        teamService.deleteTeam(currentTenantUser.getTenantId(), teamId);
    }

    // ── Tenant-wide lists (agents only see their own records) ──────────────────

    @GetMapping("/leads")
    public List<LeadResponse> listAllLeads(@AuthenticationPrincipal TenantUser currentTenantUser) {
        return leadService.listLeads(currentTenantUser.getTenantId());
    }

    @GetMapping("/clients")
    public List<ClientResponse> listAllClients(@AuthenticationPrincipal TenantUser currentTenantUser) {
        return clientService.listClients(currentTenantUser.getTenantId());
    }

    @GetMapping("/properties")
    public List<PropertyResponse> listAllProperties(@AuthenticationPrincipal TenantUser currentTenantUser) {
        return propertyService.listProperties(currentTenantUser.getTenantId());
    }

    @GetMapping("/appointments")
    public List<AppointmentResponse> listAllAppointments(@AuthenticationPrincipal TenantUser currentTenantUser) {
        return appointmentService.listAppointments(currentTenantUser.getTenantId());
    }

    @GetMapping("/deals")
    public List<DealResponse> listAllDeals(@AuthenticationPrincipal TenantUser currentTenantUser) {
        return dealService.listDeals(currentTenantUser.getTenantId());
    }

    @GetMapping("/tasks")
    public List<TaskResponse> listAllTasks(@AuthenticationPrincipal TenantUser currentTenantUser) {
        return taskService.listTasks(currentTenantUser.getTenantId());
    }

    // ── Lead Assignment ────────────────────────────────────────────────────────

    @PatchMapping("/leads/{leadId}/assign")
    public LeadResponse assignLead(@AuthenticationPrincipal TenantUser currentTenantUser,
                                   @PathVariable UUID leadId,
                                   @Valid @RequestBody AssignLeadRequest request) {
        return leadService.assignLead(currentTenantUser.getTenantId(), leadId, request.agentId());
    }

    // ── Company Settings ───────────────────────────────────────────────────────

    @GetMapping("/settings")
    public CompanySettingsResponse getSettings(@AuthenticationPrincipal TenantUser currentTenantUser) {
        return companySettingsService.getSettings(currentTenantUser.getTenantId());
    }

    @PutMapping("/settings")
    public CompanySettingsResponse updateSettings(@AuthenticationPrincipal TenantUser currentTenantUser,
                                                  @RequestBody UpdateCompanySettingsRequest request) {
        return companySettingsService.updateSettings(currentTenantUser.getTenantId(), request);
    }

    @GetMapping("/settings/offices")
    public List<OfficeLocationResponse> listOffices(@AuthenticationPrincipal TenantUser currentTenantUser) {
        return companySettingsService.listOffices(currentTenantUser.getTenantId());
    }

    @PostMapping("/settings/offices")
    public ResponseEntity<OfficeLocationResponse> addOffice(@AuthenticationPrincipal TenantUser currentTenantUser,
                                                             @Valid @RequestBody CreateOfficeLocationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(companySettingsService.addOffice(currentTenantUser.getTenantId(), request));
    }

    @DeleteMapping("/settings/offices/{officeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteOffice(@AuthenticationPrincipal TenantUser currentTenantUser,
                             @PathVariable UUID officeId) {
        companySettingsService.deleteOffice(currentTenantUser.getTenantId(), officeId);
    }
}
